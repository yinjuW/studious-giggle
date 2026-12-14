package org.example.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.example.common.R;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 【本类负责】
 * 1. 用户名密码登录、注册。
 * 2. 当前会话信息（/me）、登出。
 * 3. 找回密码：发验证码、凭验证码重置密码。
 * 接口前缀：/api/auth。业务在 AuthService；登录与会话依赖 Cookie，多数接口需 Token 头通过拦截器。
 *
 * 【涉及前端】src/main/resources/flight/src/views/
 * - Login.vue：/login（管理员与普通用户共用入口）
 * - Register.vue：/register
 * - ResetPassword.vue：/reset-password
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** 用户名密码登录；前端：{@code POST}，参数 {@code username}、{@code password}（表单或 URL 查询均可，以项目前端为准），无 JSON body 要求。 */
    @PostMapping("/login")
    public R login(@RequestParam String username, @RequestParam String password) {
        return authService.login(username, password);
    }

    /** 用户注册；{@code POST} JSON {@code body}（用户名、手机号、密码等）。 */
    @PostMapping("/register")
    public R register(@RequestBody Map<String, Object> body) {
        return authService.register(body);
    }

    /**
     * 返回当前会话中的用户标识与角色（需已登录）。
     * <p>前端：{@code GET /api/auth/me}，无查询参数、无请求体；依赖 Session（及登录时下发的 {@code Token} 头以通过拦截器）。
     */
    @GetMapping("/me")
    public R me(HttpServletRequest request) {
        return R.ok().put("userId", request.getSession().getAttribute("userId"))
            .put("username", request.getSession().getAttribute("username"))
            .put("role", request.getSession().getAttribute("role"))
            .put("adminRole", request.getSession().getAttribute("adminRole"));
    }

    /** 登出；可选请求头 {@code Token}；无 JSON 体要求。 */
    @PostMapping("/logout")
    public R logout(HttpServletRequest request, @RequestHeader(value = "Token", required = false) String token) {
        return authService.logout(request, token);
    }

    /**
     * 发送找回密码验证码：
     * 1) 仅对存在且状态为启用的账号生成短时验证码并存入进程内缓存；
     * 2) 同时将验证码写入标准输出日志（当前未接短信/邮件网关，便于运维与联调查看）；
     * 3) 响应体附带 {@code debugCode} 字段，供前端在无短信通道环境下完成端到端验证。
     */
    @PostMapping("/forgot-password/code")
    public R sendResetCode(@RequestBody Map<String, Object> body) {
        return authService.sendResetCode(body);
    }

    /** 校验短时验证码后更新 {@code t_user.password_hash}，成功后使该验证码失效。 */
    @PostMapping("/forgot-password/reset")
    public R resetPasswordByCode(@RequestBody Map<String, Object> body) {
        return authService.resetPasswordByCode(body);
    }
}
