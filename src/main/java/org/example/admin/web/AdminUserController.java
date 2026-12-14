package org.example.admin.web;

import jakarta.servlet.http.HttpServletRequest;
import org.example.admin.AdminService;
import org.example.admin.dto.UserCreateRequest;
import org.example.admin.dto.UserToggleStatusRequest;
import org.example.admin.dto.UserUpdateRequest;
import org.example.common.R;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 【本类负责】
 * 1. 前台注册用户分页列表、条件筛选、Excel 导出。
 * 2. 用户详情、新建、修改、删除。
 * 3. 重置密码、启用/禁用账号。
 * 4. 筛「管理员」类角色或操作管理员账号时额外校验超管。
 * 接口前缀：/api/admin。业务在 AdminService。
 *
 * 【涉及前端】src/main/resources/flight/src/views/admin/
 * - UserManage.vue：/admin/users
 * - AdminAccountManage.vue：/admin/admin-accounts（同样调本类用户接口，前端筛管理员）
 */
@RestController
@RequestMapping("/api/admin")
public class AdminUserController {
    private final AdminService adminService;

    public AdminUserController(AdminService adminService) {
        this.adminService = adminService;
    }

    /**
     * 用户分页列表。GET /api/admin/users，查询参数 username、phone、role、enabled、日期区间、page、size。
     * 筛「管理员」角色时要超管权限（防低权限改管理员）。
     * 页面：UserManage.vue、AdminAccountManage.vue
     */
    @GetMapping("/users")
    public R userList(HttpServletRequest request,
                      @RequestParam(required = false) String username,
                      @RequestParam(required = false) String phone,
                      @RequestParam(required = false) String role,
                      @RequestParam(required = false) Boolean enabled,
                      @RequestParam(required = false) String createDateStart,
                      @RequestParam(required = false) String createDateEnd,
                      @RequestParam(required = false) Integer page,
                      @RequestParam(required = false) Integer size) {
        AdminAuthSupport.assertAdmin(request);
        if ("ADMIN".equalsIgnoreCase(AdminWebUtils.str(role))) {
            AdminAuthSupport.assertSuperAdmin(request);
        }
        return R.ok(adminService.listUsersPaged(username, phone, role, enabled, createDateStart, createDateEnd, page, size));
    }

    /**
     * 用户列表 Excel 导出，条件同列表、无分页。GET /api/admin/users/export
     * 页面：UserManage.vue（导出按钮）
     */
    @GetMapping("/users/export")
    public ResponseEntity<byte[]> exportUsers(HttpServletRequest request,
                                              @RequestParam(required = false) String username,
                                              @RequestParam(required = false) String phone,
                                              @RequestParam(required = false) String role,
                                              @RequestParam(required = false) Boolean enabled,
                                              @RequestParam(required = false) String createDateStart,
                                              @RequestParam(required = false) String createDateEnd) {
        AdminAuthSupport.assertAdmin(request);
        if ("ADMIN".equalsIgnoreCase(AdminWebUtils.str(role))) {
            AdminAuthSupport.assertSuperAdmin(request);
        }
        List<Map<String, Object>> rows = adminService.listUsers(username, phone, role, enabled, createDateStart, createDateEnd);
        return AdminWebUtils.excelResponse(
            "user-list.xlsx",
            AdminWebUtils.buildWorkbook(
                "用户列表",
                new String[]{"ID", "用户名", "真实姓名", "手机号", "邮箱", "性别", "角色", "后台角色", "状态", "注册时间"},
                rows,
                row -> new Object[]{
                    row.get("id"),
                    row.get("username"),
                    row.get("realName"),
                    row.get("phone"),
                    row.get("email"),
                    AdminWebUtils.genderLabel(row.get("gender")),
                    row.get("role"),
                    AdminWebUtils.adminRoleExportLabel(row),
                    AdminWebUtils.toBool(row.get("enabled")) ? "启用" : "禁用",
                    row.get("createTime")
                })
        );
    }

    /**
     * 用户详情。GET /api/admin/users/{userId}
     * 页面：UserManage.vue、AdminAccountManage.vue
     */
    @GetMapping("/users/{userId}")
    public R userDetail(HttpServletRequest request, @PathVariable long userId) {
        AdminAuthSupport.assertAdmin(request);
        return R.ok(adminService.getUser(userId));
    }

    /**
     * 新建用户。POST JSON。创建管理员角色要超管。
     * 页面：UserManage.vue、AdminAccountManage.vue
     */
    @PostMapping("/users")
    public R createUser(HttpServletRequest request, @RequestBody UserCreateRequest body) {
        AdminAuthSupport.assertAdmin(request);
        if ("ADMIN".equalsIgnoreCase(AdminWebUtils.str(body.role()))) {
            AdminAuthSupport.assertSuperAdmin(request);
        }
        adminService.createUser(body);
        return R.ok();
    }

    /**
     * 更新用户。PUT。改的是管理员或目标已是管理员时要超管。
     * 页面：UserManage.vue、AdminAccountManage.vue
     */
    @PutMapping("/users/{userId}")
    public R updateUser(HttpServletRequest request, @PathVariable long userId, @RequestBody UserUpdateRequest body) {
        AdminAuthSupport.assertAdmin(request);
        if (AdminAuthSupport.isTargetAdmin(adminService, userId) || "ADMIN".equalsIgnoreCase(AdminWebUtils.str(body.getRole()))) {
            AdminAuthSupport.assertSuperAdmin(request);
        }
        adminService.updateUser(userId, body);
        return R.ok();
    }

    /**
     * 删除用户。DELETE。删管理员要超管。
     * 页面：UserManage.vue、AdminAccountManage.vue
     */
    @DeleteMapping("/users/{userId}")
    public R deleteUser(HttpServletRequest request, @PathVariable long userId) {
        AdminAuthSupport.assertAdmin(request);
        if (AdminAuthSupport.isTargetAdmin(adminService, userId)) {
            AdminAuthSupport.assertSuperAdmin(request);
        }
        adminService.deleteUser(userId);
        return R.ok();
    }

    /**
     * 重置密码（默认密码等由服务层定）。POST /api/admin/users/{userId}/reset-password
     * 页面：UserManage.vue、AdminAccountManage.vue
     */
    @PostMapping("/users/{userId}/reset-password")
    public R resetPassword(HttpServletRequest request, @PathVariable long userId) {
        AdminAuthSupport.assertAdmin(request);
        if (AdminAuthSupport.isTargetAdmin(adminService, userId)) {
            AdminAuthSupport.assertSuperAdmin(request);
        }
        adminService.resetUserPassword(userId);
        return R.ok().put("userId", userId).put("msg", "已重置为默认密码 123456（MD5 入库）");
    }

    /**
     * 启用/禁用账号。POST /api/admin/users/{userId}/toggle-status，body 里 enabled 可选。
     * 页面：UserManage.vue、AdminAccountManage.vue
     */
    @PostMapping("/users/{userId}/toggle-status")
    public R toggleUserStatus(HttpServletRequest request, @PathVariable long userId, @RequestBody(required = false) UserToggleStatusRequest body) {
        AdminAuthSupport.assertAdmin(request);
        if (AdminAuthSupport.isTargetAdmin(adminService, userId)) {
            AdminAuthSupport.assertSuperAdmin(request);
        }
        boolean enabled = true;
        if (body != null && body.enabled() != null) {
            enabled = body.enabled();
        }
        adminService.toggleUserStatus(userId, enabled);
        return R.ok().put("userId", userId).put("enabled", enabled);
    }
}
