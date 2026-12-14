package org.example.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.example.common.R;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/**
 * 【本类负责】
 * 1. 个人资料查询与修改、头像与通用图片上传。
 * 2. 登录密码修改。
 * 3. 乘机人档案增删改查。
 * 4. 个人统计摘要。
 * 5. 站内消息列表、未读数、单条详情、标记已读。
 * 接口前缀：/api/user。业务在 UserProfileService；均需登录 Session + Token。
 *
 * 【涉及前端】src/main/resources/flight/src/views/
 * - Profile.vue：/center/account
 * - Passengers.vue：/center/passengers
 * - user/MessageCenter.vue：/user/messages
 * （统计等可被首页/个人中心组件调用）
 */
@RestController
@RequestMapping("/api/user")
public class UserProfileController {
    private final UserProfileService userProfileService;

    public UserProfileController(UserProfileService userProfileService) {
        this.userProfileService = userProfileService;
    }

    /**
     * 查询当前登录用户个人资料（不含密码哈希）。
     * <p>前端：{@code GET /api/user/profile}，无查询参数、无请求体；依赖 Session。
     */
    @GetMapping("/profile")
    public R profile(HttpServletRequest request) {
        return userProfileService.getProfile(request);
    }

    /** 更新昵称、手机等；{@code body} 为 JSON，字段见 {@link UserProfileService#updateProfile(java.util.Map, jakarta.servlet.http.HttpServletRequest)}。 */
    @PutMapping("/profile")
    public R updateProfile(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return userProfileService.updateProfile(body, request);
    }

    /** 头像上传；前端：{@code multipart/form-data}，字段名 {@code file}。 */
    @PostMapping("/avatar/upload")
    public R uploadAvatar(@RequestParam("file") MultipartFile file) {
        return userProfileService.uploadAvatar(file);
    }

    /**
     * 通用图片上传（管理端内容运营场景复用）：
     * - 保存到 uploads/images
     * - 返回相对路径 /uploads/images/xxx，避免环境写死
     * <p>前端：{@code multipart/form-data}，字段名 {@code file}。
     */
    @PostMapping("/image/upload")
    public R uploadImage(@RequestParam("file") MultipartFile file) {
        return userProfileService.uploadImage(file);
    }

    /** 修改登录密码；{@code body} JSON 含旧密码、新密码等。 */
    @PostMapping("/password")
    public R changePassword(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return userProfileService.changePassword(body, request);
    }

    /*
     * 常用乘机人（下单时可选的乘客档案）：
     * - 统一挂在 {@code GET|POST|PUT|DELETE /api/user/passengers} 下，语义即「当前用户」的资源子集合。
     * - 每个方法都传入 {@link HttpServletRequest}，由 {@link UserProfileService} 从 Session 取登录用户 ID，
     *   只操作与该用户关联的 {@code t_passenger} 行，避免未登录或改他人数据。
     * - 新增/修改的请求体用 {@code Map<String, Object>} 承接 JSON，与前端字段名对齐；具体必填项与校验在服务层完成。
     */

    /**
     * 查询当前登录用户保存的全部常用乘机人，供个人中心列表与订票选乘客使用。
     * <p>前端：{@code GET /api/user/passengers}，无查询参数、无请求体；依赖 Session。
     */
    @GetMapping("/passengers")
    public R passengers(HttpServletRequest request) {
        return userProfileService.listPassengers(request);
    }

    /** 新增一条常用乘机人记录；{@code body} 为姓名、证件等字段的 JSON，写入后供后续订单引用。 */
    @PostMapping("/passengers")
    public R createPassenger(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        return userProfileService.createPassenger(body, request);
    }

    /** 按主键更新常用乘机人；{@code passengerId} 必须为本人名下记录，否则服务层拒绝。 */
    @PutMapping("/passengers/{passengerId}")
    public R updatePassenger(@PathVariable Long passengerId, @RequestBody Map<String, Object> body, HttpServletRequest request) {
        return userProfileService.updatePassenger(passengerId, body, request);
    }

    /** 按主键删除常用乘机人；同样仅允许删除本人名下的乘客档案。 */
    @DeleteMapping("/passengers/{passengerId}")
    public R deletePassenger(@PathVariable Long passengerId, HttpServletRequest request) {
        return userProfileService.deletePassenger(passengerId, request);
    }

    /**
     * 订单与行程等汇总统计（个人中心数字卡片）。
     * <p>前端：{@code GET /api/user/stats}，无查询参数、无请求体；依赖 Session。
     */
    @GetMapping("/stats")
    public R stats(HttpServletRequest request) {
        return userProfileService.getStats(request);
    }

    /**
     * 站内消息列表，支持筛选。
     * <p>前端：{@code GET /api/user/messages}，查询参数可选 {@code readStatus}（如已读/未读）、{@code messageType}；无请求体；依赖 Session。
     */
    @GetMapping("/messages")
    public R messages(@RequestParam(required = false) String readStatus,
                      @RequestParam(required = false) String messageType,
                      HttpServletRequest request) {
        return userProfileService.listMessages(readStatus, messageType, request);
    }

    /**
     * 未读消息条数（角标）。
     * <p>前端：{@code GET /api/user/messages/unread-count}，无查询参数、无请求体；依赖 Session。
     */
    @GetMapping("/messages/unread-count")
    public R unreadCount(HttpServletRequest request) {
        return userProfileService.getUnreadMessageCount(request);
    }

    /**
     * 单条消息详情（限本人消息）。
     * <p>前端：{@code GET /api/user/messages/{messageId}}，路径变量 {@code messageId}；无请求体；依赖 Session。
     */
    @GetMapping("/messages/{messageId}")
    public R messageDetail(@PathVariable Long messageId, HttpServletRequest request) {
        return userProfileService.getMessageDetail(messageId, request);
    }

    /** 将某条消息标为已读；路径变量 {@code messageId}。 */
    @PutMapping("/messages/{messageId}/read")
    public R markRead(@PathVariable Long messageId, HttpServletRequest request) {
        return userProfileService.markMessageRead(messageId, request);
    }
}
