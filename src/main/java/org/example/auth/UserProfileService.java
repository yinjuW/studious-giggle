package org.example.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.example.common.BusinessException;
import org.example.common.R;
import org.example.common.SessionUserIds;
import org.example.util.GenderUtil;
import org.example.util.PasswordUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 用户中心业务：资料、头像/通用图上传、改密、常用乘客、出行统计、站内消息。
 * <p>
 * {@link UserProfileController} 只做 HTTP 映射；当前用户从 {@link HttpServletRequest#getSession()} 读取 {@code userId}。
 */
@Service
public class UserProfileService {
    private static final long AVATAR_MAX_SIZE = 2 * 1024 * 1024L;
    private static final long IMAGE_MAX_SIZE = 8 * 1024 * 1024L;
    private static final Set<String> AVATAR_TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/gif");

    private final JdbcTemplate jdbcTemplate;

    public UserProfileService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** 查询当前用户展示字段（不含密码）。 */
    public R getProfile(HttpServletRequest request) {
        Long userId = currentUserId(request);
        Map<String, Object> row = jdbcTemplate.queryForMap(
            "select user_id as userId, username, nickname, avatar, phone, id_card as idCard, gender from t_user where user_id = ?",
            userId
        );
        return R.ok(row);
    }

    /** 更新昵称、头像 URL、手机、性别（与历史接口一致，不更新 id_card 列）。 */
    public R updateProfile(Map<String, Object> body, HttpServletRequest request) {
        Long userId = currentUserId(request);
        String nickname = nullableTrim(body.get("nickname"));
        String avatar = nullableTrim(body.get("avatar"));
        String phone = nullableTrim(body.get("phone"));
        String idCard = nullableTrim(body.get("idCard"));
        int gender = GenderUtil.normalizeGender(body.get("gender"), idCard);
        jdbcTemplate.update(
            "update t_user set nickname = ?, avatar = ?, phone = ?, gender = ?, update_time = now() where user_id = ?",
            nickname, avatar, phone, gender, userId
        );
        return R.ok();
    }

    /** 头像上传：校验类型与大小，写入 {@code uploads/avatars}，返回同源相对路径（与 {@link #uploadImage} 一致，便于多环境）。 */
    public R uploadAvatar(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请上传头像文件");
        }
        if (file.getSize() > AVATAR_MAX_SIZE) {
            throw new BusinessException("头像文件不能超过2MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !AVATAR_TYPES.contains(contentType.toLowerCase())) {
            throw new BusinessException("仅支持 jpg/png/webp/gif 图片");
        }
        String ext = extensionFromContentType(contentType);
        String fileName = "avatar_" + System.currentTimeMillis() + "_" + UUID.randomUUID().toString().replace("-", "") + ext;
        Path dir = Paths.get("uploads", "avatars").toAbsolutePath().normalize();
        Path target = dir.resolve(fileName);
        try {
            Files.createDirectories(dir);
            Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BusinessException("头像上传失败，请稍后重试");
        }
        String relativeUrl = "/uploads/avatars/" + fileName;
        return R.ok().put("url", relativeUrl);
    }

    /**
     * 通用图片上传：写入 {@code uploads/images}，返回相对路径（便于多环境）。
     */
    public R uploadImage(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请上传图片文件");
        }
        if (file.getSize() > IMAGE_MAX_SIZE) {
            throw new BusinessException("图片文件不能超过8MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !AVATAR_TYPES.contains(contentType.toLowerCase())) {
            throw new BusinessException("仅支持 jpg/png/webp/gif 图片");
        }
        String ext = extensionFromContentType(contentType);
        String fileName = "img_" + System.currentTimeMillis() + "_" + UUID.randomUUID().toString().replace("-", "") + ext;
        Path dir = Paths.get("uploads", "images").toAbsolutePath().normalize();
        Path target = dir.resolve(fileName);
        try {
            Files.createDirectories(dir);
            Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new BusinessException("图片上传失败，请稍后重试");
        }
        String relativeUrl = "/uploads/images/" + fileName;
        return R.ok().put("url", relativeUrl);
    }

    /** 修改登录密码（需旧密码校验）。 */
    public R changePassword(Map<String, Object> body, HttpServletRequest request) {
        Long userId = currentUserId(request);
        String oldPassword = nullableTrim(body.get("oldPassword"));
        String newPassword = nullableTrim(body.get("newPassword"));
        if (oldPassword == null || newPassword == null || newPassword.length() < 6) {
            throw new BusinessException("密码参数不合法");
        }
        String stored = jdbcTemplate.queryForObject("select password_hash from t_user where user_id = ?", String.class, userId);
        if (stored == null || !PasswordUtil.matches(oldPassword, stored)) {
            throw new BusinessException("旧密码不正确");
        }
        jdbcTemplate.update(
            "update t_user set password_hash = ?, update_time = now() where user_id = ?",
            PasswordUtil.hashForStore(newPassword),
            userId
        );
        return R.ok();
    }

    /** 当前用户常用乘客列表。 */
    public R listPassengers(HttpServletRequest request) {
        Long userId = currentUserId(request);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select passenger_id as passengerId, passenger_name as passengerName, cert_type as certType, cert_no as certNo, phone, gender "
                + "from t_passenger where user_id = ? order by passenger_id desc",
            userId
        );
        return R.ok(rows);
    }

    /** 新增常用乘客。 */
    public R createPassenger(Map<String, Object> body, HttpServletRequest request) {
        Long userId = currentUserId(request);
        String passengerName = required(body.get("passengerName"), "乘客姓名不能为空");
        String certType = nullableTrim(body.get("certType"));
        String certNo = required(body.get("certNo"), "证件号不能为空");
        String phone = nullableTrim(body.get("phone"));
        int gender = GenderUtil.normalizeGender(body.get("gender"), certNo);
        if (certType == null) {
            certType = "ID_CARD";
        }
        jdbcTemplate.update(
            "insert into t_passenger(user_id, passenger_name, cert_type, cert_no, phone, gender, create_time, update_time) "
                + "values(?,?,?,?,?,?,now(),now())",
            userId, passengerName, certType, certNo, phone, gender
        );
        return R.ok();
    }

    /** 更新本人名下乘客。 */
    public R updatePassenger(Long passengerId, Map<String, Object> body, HttpServletRequest request) {
        Long userId = currentUserId(request);
        String passengerName = required(body.get("passengerName"), "乘客姓名不能为空");
        String certType = nullableTrim(body.get("certType"));
        String certNo = required(body.get("certNo"), "证件号不能为空");
        String phone = nullableTrim(body.get("phone"));
        int gender = GenderUtil.normalizeGender(body.get("gender"), certNo);
        if (certType == null) {
            certType = "ID_CARD";
        }
        int updated = jdbcTemplate.update(
            "update t_passenger set passenger_name = ?, cert_type = ?, cert_no = ?, phone = ?, gender = ?, update_time = now() "
                + "where passenger_id = ? and user_id = ?",
            passengerName, certType, certNo, phone, gender, passengerId, userId
        );
        if (updated == 0) {
            throw new BusinessException("乘客不存在");
        }
        return R.ok();
    }

    /** 删除本人名下乘客。 */
    public R deletePassenger(Long passengerId, HttpServletRequest request) {
        Long userId = currentUserId(request);
        int updated = jdbcTemplate.update(
            "delete from t_passenger where passenger_id = ? and user_id = ?",
            passengerId, userId
        );
        if (updated == 0) {
            throw new BusinessException("乘客不存在");
        }
        return R.ok();
    }

    /** 用户订单与完成行程数量统计。 */
    public R getStats(HttpServletRequest request) {
        Long userId = currentUserId(request);
        Map<String, Object> row = jdbcTemplate.queryForMap(
            "select "
                + "(select count(1) from t_flight_order where user_id = ?) as totalOrders, "
                + "(select count(1) from t_flight_order where user_id = ? and order_status in ('CHECKED_IN','COMPLETED')) as completedFlights",
            userId, userId
        );
        return R.ok(row);
    }

    /** 站内消息列表，支持已读/未读与类型筛选。 */
    public R listMessages(String readStatus, String messageType, HttpServletRequest request) {
        Long userId = currentUserId(request);
        StringBuilder sql = new StringBuilder(
            "select message_id as id, user_id as userId, title, content, message_type as messageType, "
                + "related_type as relatedType, related_id as relatedId, is_read as isRead, create_time as createTime "
                + "from t_user_message where user_id = ?"
        );
        List<Object> args = new ArrayList<>();
        args.add(userId);
        if ("UNREAD".equalsIgnoreCase(readStatus)) {
            sql.append(" and is_read = 0");
        } else if ("READ".equalsIgnoreCase(readStatus)) {
            sql.append(" and is_read = 1");
        }
        if (messageType != null && !messageType.isBlank()) {
            sql.append(" and message_type = ?");
            args.add(messageType.trim());
        }
        sql.append(" order by create_time desc");
        return R.ok(jdbcTemplate.queryForList(sql.toString(), args.toArray()));
    }

    /** 未读消息条数。 */
    public R getUnreadMessageCount(HttpServletRequest request) {
        Long userId = currentUserId(request);
        Long count = jdbcTemplate.queryForObject(
            "select count(*) from t_user_message where user_id = ? and is_read = 0",
            Long.class,
            userId
        );
        long c = count == null ? 0L : count;
        // 与前端约定一致：放在 data 内，便于 axios 拦截器返回体上统一读 res.data.count
        return R.ok(Map.of("count", c));
    }

    /** 单条消息详情（限本人）。 */
    public R getMessageDetail(Long messageId, HttpServletRequest request) {
        Long userId = currentUserId(request);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select message_id as id, user_id as userId, title, content, message_type as messageType, "
                + "related_type as relatedType, related_id as relatedId, is_read as isRead, create_time as createTime "
                + "from t_user_message where message_id = ? and user_id = ?",
            messageId, userId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("消息不存在");
        }
        return R.ok(rows.get(0));
    }

    /** 将消息标为已读。 */
    public R markMessageRead(Long messageId, HttpServletRequest request) {
        Long userId = currentUserId(request);
        int updated = jdbcTemplate.update(
            "update t_user_message set is_read = 1 where message_id = ? and user_id = ?",
            messageId, userId
        );
        if (updated == 0) {
            throw new BusinessException("消息不存在");
        }
        return R.ok();
    }

    private Long currentUserId(HttpServletRequest request) {
        return SessionUserIds.requireUserId(request);
    }

    private String nullableTrim(Object raw) {
        if (raw == null) {
            return null;
        }
        String value = String.valueOf(raw).trim();
        return value.isEmpty() ? null : value;
    }

    private String required(Object raw, String message) {
        String value = nullableTrim(raw);
        if (value == null) {
            throw new BusinessException(message);
        }
        return value;
    }

    private String extensionFromContentType(String contentType) {
        return switch (contentType.toLowerCase()) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            case "image/gif" -> ".gif";
            default -> ".png";
        };
    }
}
