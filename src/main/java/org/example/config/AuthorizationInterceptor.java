package org.example.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.example.admin.auth.AdminAuthPermissionService;
import org.example.auth.TokenStore;
import org.example.common.R;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 请求拦截：除公开接口白名单外，必须携带有效 {@code Token} 请求头。
 * 校验通过后把用户标识写入 {@link jakarta.servlet.http.HttpSession}，供 Controller 使用。
 */
@Component
public class AuthorizationInterceptor implements HandlerInterceptor {
    private final TokenStore tokenStore;
    private final AdminAuthPermissionService adminAuthPermissionService;
    private final ObjectMapper objectMapper;

    public AuthorizationInterceptor(TokenStore tokenStore, AdminAuthPermissionService adminAuthPermissionService, ObjectMapper objectMapper) {
        this.tokenStore = tokenStore;
        this.adminAuthPermissionService = adminAuthPermissionService;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 公开接口通过白名单放行，避免依赖注解解析导致的编译不稳定
        if (isPublicEndpoint(request)) {
            return true;
        }

        TokenStore.TokenUser tokenUser = tokenStore.validate(request.getHeader("Token"));
        if (tokenUser == null) {
            response.setStatus(200);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(objectMapper.writeValueAsString(R.error(401, "请先登录")));
            return false;
        }

        String method = request.getMethod();
        String path = normalizedPath(request);
        String username = tokenUser.username();
        boolean isAdminApi = path.startsWith("/api/admin");
        boolean isAdmin = adminAuthPermissionService.isAdminAccount(username);

        if (isAdminApi && !isAdmin) {
            response.setStatus(200);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(objectMapper.writeValueAsString(R.error(403, "仅管理员可访问")));
            return false;
        }

        // /api/admin/permissions/me 允许任意管理员访问，用于前端加载菜单权限
        if (isAdminApi && !"/api/admin/permissions/me".equals(path)
            && !adminAuthPermissionService.canAccessAdminApi(username, method, path)) {
            response.setStatus(200);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write(objectMapper.writeValueAsString(R.error(403, "当前账号无此模块权限")));
            return false;
        }

        // 与前端约定：后续接口从 Session 取当前用户与角色
        request.getSession().setAttribute("userId", tokenUser.userId());
        request.getSession().setAttribute("username", username);
        request.getSession().setAttribute("role", isAdmin ? "ADMIN" : tokenUser.role());
        request.getSession().setAttribute("adminRole", adminAuthPermissionService.getAdminRole(username));
        return true;
    }

    /**
     * 管理端写操作在请求完成后记一条操作日志，带上 HTTP 状态（便于审计区分成功与异常响应）。
     */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        String path = normalizedPath(request);
        if (!path.startsWith("/api/admin")) {
            return;
        }
        String method = request.getMethod();
        if (!isWriteMethod(method)) {
            return;
        }
        String username = String.valueOf(request.getSession().getAttribute("username"));
        if (username == null || username.isBlank() || "null".equalsIgnoreCase(username)) {
            return;
        }
        StringBuilder detail = new StringBuilder();
        detail.append("httpStatus=").append(response.getStatus());
        if (ex != null) {
            detail.append(";ex=").append(ex.getClass().getSimpleName());
        }
        String query = request.getQueryString();
        if (query != null && !query.isBlank()) {
            String q = query.length() > 160 ? query.substring(0, 160) + "..." : query;
            detail.append(";query=").append(q);
        }
        adminAuthPermissionService.logAdminAction(username, method, path, detail.toString(), request.getRemoteAddr());
    }

    private boolean isPublicEndpoint(HttpServletRequest request) {
        String method = request.getMethod();
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        String path = (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx))
                ? uri.substring(ctx.length())
                : uri;

        if ("POST".equalsIgnoreCase(method) && "/api/auth/login".equals(path)) {
            return true;
        }
        if ("POST".equalsIgnoreCase(method) && "/api/auth/register".equals(path)) {
            return true;
        }
        if ("POST".equalsIgnoreCase(method) && "/api/auth/forgot-password/code".equals(path)) {
            return true;
        }
        if ("POST".equalsIgnoreCase(method) && "/api/auth/forgot-password/reset".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && "/api/cities".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && "/api/airports".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && "/api/airports/search".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && "/api/airports/one".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && "/api/ads".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && "/api/flights/search".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && "/api/flights/status".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && path.matches("^/api/flights/\\d+/availability$")) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && "/api/hotels".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && path.matches("^/api/hotels/\\d+$")) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && "/api/strategy".equals(path)) {
            return true;
        }
        if ("GET".equalsIgnoreCase(method) && path.startsWith("/api/map")) {
            return true;
        }
        return "GET".equalsIgnoreCase(method) && path.matches("^/api/strategy/\\d+$");
    }

    private String normalizedPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        return (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx))
            ? uri.substring(ctx.length())
            : uri;
    }

    private boolean isWriteMethod(String method) {
        return "POST".equalsIgnoreCase(method)
            || "PUT".equalsIgnoreCase(method)
            || "PATCH".equalsIgnoreCase(method)
            || "DELETE".equalsIgnoreCase(method);
    }
}

