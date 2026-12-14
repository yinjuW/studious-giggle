package org.example.special;

import jakarta.servlet.http.HttpServletRequest;
import org.example.common.BusinessException;
import org.example.common.R;
import org.example.common.SessionUserIds;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 用户端特殊旅客服务：可选订单、我的申请列表/详情、创建与更新（待审核可改）。
 * <p>
 * {@link SpecialPassengerServiceController} 仅负责 HTTP 映射；与 {@code /api/admin/special-passenger-services} 职责分离。
 */
@Service
public class UserSpecialPassengerService {
    private static final Pattern PASSENGER_ID_PATTERN = Pattern.compile("\"passengerId\"\\s*:\\s*(\\d+)");
    private final JdbcTemplate jdbcTemplate;

    public UserSpecialPassengerService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public R listEligibleOrders(HttpServletRequest request) {
        Long userId = currentUserId(request);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select o.order_id as id, o.order_no as orderNo, o.order_status as status, "
                + "o.flight_id as flightId, f.flight_no as flightNo, "
                + "f.depart_time as departureTime, f.arrive_time as arrivalTime, "
                + "dc.city_name as departureCity, ac.city_name as arrivalCity "
                + "from t_flight_order o "
                + "join t_flight f on f.flight_id = o.flight_id "
                + "join t_city dc on dc.city_id = f.departure_city_id "
                + "join t_city ac on ac.city_id = f.arrive_city_id "
                + "where o.user_id = ? "
                + "and o.order_status = 'PAID' "
                + "and f.depart_time > now() "
                + "and not exists (select 1 from t_checkin c where c.order_id = o.order_id and c.checkin_status = 'CHECKED') "
                + "order by f.depart_time asc, o.order_id desc",
            userId
        );
        return R.ok(rows);
    }

    public R listOrderOptions(HttpServletRequest request) {
        Long userId = currentUserId(request);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select o.order_id as id, o.order_no as orderNo, o.order_status as status, "
                + "o.flight_id as flightId, f.flight_no as flightNo, "
                + "f.depart_time as departureTime, f.arrive_time as arrivalTime, "
                + "dc.city_name as departureCity, ac.city_name as arrivalCity, "
                + "(select count(*) from t_checkin c where c.order_id=o.order_id and c.checkin_status='CHECKED') as checkedCount "
                + "from t_flight_order o "
                + "join t_flight f on f.flight_id = o.flight_id "
                + "join t_city dc on dc.city_id = f.departure_city_id "
                + "join t_city ac on ac.city_id = f.arrive_city_id "
                + "where o.user_id = ? "
                + "order by f.depart_time asc, o.order_id desc",
            userId
        );

        List<Map<String, Object>> result = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new HashMap<>(row);
            boolean canApply = true;
            String unavailableReason = "";

            String status = String.valueOf(row.get("status"));
            if (!"PAID".equalsIgnoreCase(status)) {
                canApply = false;
                unavailableReason = "仅已支付订单可申请";
            }

            Object departObj = row.get("departureTime");
            if (canApply && departObj instanceof java.sql.Timestamp ts && ts.toLocalDateTime().isBefore(now)) {
                canApply = false;
                unavailableReason = "航班已起飞";
            }

            Number checkedCount = (Number) row.get("checkedCount");
            if (canApply && checkedCount != null && checkedCount.longValue() > 0) {
                canApply = false;
                unavailableReason = "订单已值机";
            }

            item.put("canApply", canApply);
            item.put("unavailableReason", unavailableReason);
            result.add(item);
        }
        return R.ok(result);
    }

    public R listMyApplications(HttpServletRequest request, String serviceType, String status, String keyword) {
        Long userId = currentUserId(request);
        StringBuilder sql = new StringBuilder(
            "select s.service_id as id, s.service_no as serviceNo, s.order_id as orderId, o.order_no as orderNo, "
                + "s.user_id as userId, s.service_type as serviceType, s.passenger_info as passengerInfo, "
                + "s.service_requirement as serviceRequirement, s.material_urls as materialUrls, "
                + "s.status as status, s.audit_opinion as auditOpinion, s.audit_time as auditTime, "
                + "s.apply_time as applyTime, s.create_time as createTime, s.update_time as updateTime "
                + "from t_special_passenger_service s "
                + "left join t_flight_order o on o.order_id = s.order_id "
                + "where s.user_id = ?"
        );
        List<Object> args = new ArrayList<>();
        args.add(userId);
        if (serviceType != null && !serviceType.isBlank()) {
            sql.append(" and s.service_type = ?");
            args.add(serviceType.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" and s.status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" and (s.service_no like ? or o.order_no like ?)");
            String kw = "%" + keyword.trim() + "%";
            args.add(kw);
            args.add(kw);
        }
        sql.append(" order by s.service_id desc");
        return R.ok(jdbcTemplate.queryForList(sql.toString(), args.toArray()));
    }

    public R getMyDetail(long serviceId, HttpServletRequest request) {
        Long userId = currentUserId(request);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select s.service_id as id, s.service_no as serviceNo, s.order_id as orderId, o.order_no as orderNo, "
                + "s.user_id as userId, s.service_type as serviceType, s.passenger_info as passengerInfo, "
                + "s.service_requirement as serviceRequirement, s.material_urls as materialUrls, "
                + "s.status as status, s.audit_opinion as auditOpinion, s.audit_time as auditTime, "
                + "s.apply_time as applyTime, s.create_time as createTime, s.update_time as updateTime "
                + "from t_special_passenger_service s "
                + "left join t_flight_order o on o.order_id = s.order_id "
                + "where s.service_id = ? and s.user_id = ?",
            serviceId,
            userId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("申请不存在或无权限查看");
        }
        return R.ok(rows.get(0));
    }

    @Transactional
    public R createApplication(Map<String, Object> body, HttpServletRequest request) {
        Long userId = currentUserId(request);
        long orderId = parseLong(body.get("orderId"), "请选择关联订单");
        String serviceType = str(body.get("serviceType"));
        String passengerInfo = str(body.get("passengerInfo"));
        String serviceRequirement = str(body.get("serviceRequirement"));
        String materialUrls = str(body.get("materialUrls"));

        requireText(serviceType, "服务类型不能为空");
        assertOrderCanApply(userId, orderId);
        assertNoDuplicate(orderId, userId, serviceType, null);
        assertServiceGenderRule(userId, serviceType, passengerInfo);

        String serviceNo = "SPS" + DateTimeFormatter.ofPattern("yyyyMMddHHmmss").format(LocalDateTime.now())
            + ThreadLocalRandom.current().nextInt(100, 999);
        jdbcTemplate.update(
            "insert into t_special_passenger_service("
                + "service_no, order_id, user_id, service_type, passenger_info, service_requirement, material_urls, "
                + "status, apply_time, create_time, update_time"
                + ") values(?,?,?,?,?,?,?, 'PENDING', now(), now(), now())",
            serviceNo,
            orderId,
            userId,
            serviceType,
            passengerInfo.isBlank() ? null : passengerInfo,
            serviceRequirement.isBlank() ? null : serviceRequirement,
            materialUrls.isBlank() ? null : materialUrls
        );
        return R.ok().put("serviceNo", serviceNo);
    }

    @Transactional
    public R updateApplication(long serviceId, Map<String, Object> body, HttpServletRequest request) {
        Long userId = currentUserId(request);
        Map<String, Object> current = getOwnedService(serviceId, userId);
        String currentStatus = String.valueOf(current.get("status"));
        if (!"PENDING".equalsIgnoreCase(currentStatus)) {
            throw new BusinessException("仅待审核状态可编辑或取消");
        }

        String newStatus = str(body.get("status")).toUpperCase();
        if ("CANCELLED".equals(newStatus)) {
            jdbcTemplate.update(
                "update t_special_passenger_service set status='CANCELLED', update_time=now() where service_id=? and user_id=?",
                serviceId,
                userId
            );
            return R.ok();
        }

        long orderId = parseLong(body.get("orderId"), "请选择关联订单");
        String serviceType = str(body.get("serviceType"));
        String passengerInfo = str(body.get("passengerInfo"));
        String serviceRequirement = str(body.get("serviceRequirement"));
        String materialUrls = str(body.get("materialUrls"));

        requireText(serviceType, "服务类型不能为空");
        assertOrderCanApply(userId, orderId);
        assertNoDuplicate(orderId, userId, serviceType, serviceId);
        assertServiceGenderRule(userId, serviceType, passengerInfo);

        jdbcTemplate.update(
            "update t_special_passenger_service set order_id=?, service_type=?, passenger_info=?, "
                + "service_requirement=?, material_urls=?, update_time=now() "
                + "where service_id=? and user_id=?",
            orderId,
            serviceType,
            passengerInfo.isBlank() ? null : passengerInfo,
            serviceRequirement.isBlank() ? null : serviceRequirement,
            materialUrls.isBlank() ? null : materialUrls,
            serviceId,
            userId
        );
        return R.ok();
    }

    private Map<String, Object> getOwnedService(long serviceId, Long userId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select service_id, user_id, status from t_special_passenger_service where service_id=? and user_id=?",
            serviceId,
            userId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("申请不存在或无权限操作");
        }
        return rows.get(0);
    }

    private void assertOrderCanApply(Long userId, long orderId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
            "select o.order_id, o.order_status, "
                + "f.depart_time as departTime, "
                + "(select count(*) from t_checkin c where c.order_id=o.order_id and c.checkin_status='CHECKED') as checkedCount "
                + "from t_flight_order o join t_flight f on f.flight_id = o.flight_id where o.order_id=? and o.user_id=?",
            orderId,
            userId
        );
        if (rows.isEmpty()) {
            throw new BusinessException("订单不存在或不属于当前用户");
        }
        String orderStatus = String.valueOf(rows.get(0).get("order_status"));
        if (!"PAID".equalsIgnoreCase(orderStatus)) {
            throw new BusinessException("仅已支付订单可提交特殊旅客服务申请");
        }
        Object departObj = rows.get(0).get("departTime");
        if (departObj instanceof java.sql.Timestamp ts) {
            if (ts.toLocalDateTime().isBefore(LocalDateTime.now())) {
                throw new BusinessException("航班已起飞，无法提交特殊旅客服务申请");
            }
        }
        Number checkedCount = (Number) rows.get(0).get("checkedCount");
        if (checkedCount != null && checkedCount.longValue() > 0) {
            throw new BusinessException("订单已值机，无法提交特殊旅客服务申请");
        }
    }

    private void assertNoDuplicate(long orderId, long userId, String serviceType, Long excludeServiceId) {
        StringBuilder sql = new StringBuilder(
            "select count(*) from t_special_passenger_service where order_id=? and user_id=? and service_type=?"
        );
        List<Object> args = new ArrayList<>();
        args.add(orderId);
        args.add(userId);
        args.add(serviceType);
        if (excludeServiceId != null) {
            sql.append(" and service_id <> ?");
            args.add(excludeServiceId);
        }
        Long count = jdbcTemplate.queryForObject(sql.toString(), Long.class, args.toArray());
        if (count != null && count > 0) {
            throw new BusinessException("同一订单同一服务类型仅可提交一次");
        }
    }

    private void assertServiceGenderRule(Long userId, String serviceType, String passengerInfo) {
        if (!"PREGNANCY_CARE".equalsIgnoreCase(serviceType)) {
            return;
        }
        Long passengerId = parsePassengerId(passengerInfo);
        if (passengerId == null) {
            throw new BusinessException("孕妇服务需绑定乘客信息");
        }
        Integer gender = jdbcTemplate.queryForObject(
            "select ifnull(gender,0) from t_passenger where passenger_id=? and user_id=?",
            Integer.class,
            passengerId,
            userId
        );
        if (gender == null || gender != 2) {
            throw new BusinessException("该服务仅女性旅客可申请");
        }
    }

    private Long parsePassengerId(String passengerInfo) {
        if (passengerInfo == null || passengerInfo.isBlank()) {
            return null;
        }
        Matcher matcher = PASSENGER_ID_PATTERN.matcher(passengerInfo);
        if (!matcher.find()) {
            return null;
        }
        try {
            return Long.parseLong(matcher.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Long currentUserId(HttpServletRequest request) {
        return SessionUserIds.requireUserId(request);
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private static long parseLong(Object o, String msg) {
        if (o == null) {
            throw new BusinessException(msg);
        }
        try {
            return Long.parseLong(String.valueOf(o));
        } catch (NumberFormatException e) {
            throw new BusinessException(msg);
        }
    }

    private static void requireText(String value, String msg) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(msg);
        }
    }
}
