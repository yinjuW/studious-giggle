package org.example.admin.web;

import jakarta.servlet.http.HttpServletRequest;
import org.example.admin.AdminService;
import org.example.common.BusinessException;

/**
 * 给各个 Admin*Controller 用的鉴权小工具：看 Session 里是不是管理员、是不是超级管理员。
 * 不对应单独页面；拦截器里会先过 Token，这里再拦一层「后台角色」。
 */
public final class AdminAuthSupport {

    private AdminAuthSupport() {
    }

    /** Session 里 role 必须是 ADMIN，否则抛业务异常（前端会当错误提示）。 */
    public static void assertAdmin(HttpServletRequest request) {
        String role = String.valueOf(request.getSession().getAttribute("role"));
        if (!"ADMIN".equalsIgnoreCase(role)) {
            throw new BusinessException("仅管理员可访问");        }
    }

    /** Session 里 adminRole 必须是 SUPER_ADMIN，用于改权限矩阵、动管理员账号等敏感操作。 */
    public static void assertSuperAdmin(HttpServletRequest request) {
        String adminRole = String.valueOf(request.getSession().getAttribute("adminRole"));
        if (!"SUPER_ADMIN".equalsIgnoreCase(adminRole)) {
            throw new BusinessException("仅超级管理员可操作");
        }
    }

    /** 判断某个 userId 在库里是不是 ADMIN 角色，给「改/删管理员」前再套一层超管校验用。 */
    public static boolean isTargetAdmin(AdminService adminService, long userId) {
        Object role = adminService.getUser(userId).get("role");
        return "ADMIN".equalsIgnoreCase(String.valueOf(role));
    }
}
