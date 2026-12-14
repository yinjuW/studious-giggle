package org.example.auth;

import jakarta.servlet.http.HttpServletRequest;
import org.example.admin.auth.AdminAuthPermissionService;
import org.example.common.R;
import org.example.util.GenderUtil;
import org.example.util.PasswordUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

/**
 * 用户端认证业务：登录、注册、找回密码验证码与重置；依赖 {@link TokenStore} 与管理员角色解析。
 * <p>
 * {@link AuthController} 仅负责映射 HTTP 与 {@link R}；会话字段写入仍由拦截器/登录成功后的流程配合完成。
 */
@Service
public class AuthService {
    private static final Pattern PHONE_PATTERN = Pattern.compile("^1\\d{10}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final String LOGIN_ERROR_MSG = "用户名/手机号/邮箱或密码错误";
    private static final long RESET_CODE_TTL_MS = 5 * 60 * 1000L;
    private static final Map<String, ResetCodeRecord> RESET_CODES = new ConcurrentHashMap<>();

    private final JdbcTemplate jdbcTemplate;
    private final TokenStore tokenStore;
    private final AdminAuthPermissionService adminAuthPermissionService;

    public AuthService(
        JdbcTemplate jdbcTemplate,
        TokenStore tokenStore,
        AdminAuthPermissionService adminAuthPermissionService
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.tokenStore = tokenStore;
        this.adminAuthPermissionService = adminAuthPermissionService;
    }

    /**
     * 用户名 / 手机号 / 邮箱 + 密码登录；成功签发 Token 并返回角色信息。
     */
    public R login(String username, String password) {
        try {
            String loginIdentity = trim(username);
            if (loginIdentity == null || password == null) {
                return R.error(LOGIN_ERROR_MSG);
            }
            Map<String, Object> row = findUserByLoginIdentity(loginIdentity);
            if (row == null) {
                return R.error(LOGIN_ERROR_MSG);
            }
            int status = ((Number) row.get("status")).intValue();
            if (status != 1) {
                return R.error(LOGIN_ERROR_MSG);
            }
            String storedHash = String.valueOf(row.get("password_hash"));
            if (!PasswordUtil.matches(password, storedHash)) {
                return R.error(LOGIN_ERROR_MSG);
            }
            if (!PasswordUtil.isBcryptHash(storedHash)) {
                jdbcTemplate.update(
                    "update t_user set password_hash = ?, update_time = now() where user_id = ?",
                    PasswordUtil.hashForStore(password),
                    ((Number) row.get("user_id")).longValue()
                );
            }
            String actualUsername = String.valueOf(row.get("username"));
            String role = adminAuthPermissionService.isAdminAccount(actualUsername) ? "ADMIN" : "USER";
            String adminRole = "ADMIN".equals(role) ? adminAuthPermissionService.getAdminRole(actualUsername) : null;
            String token = tokenStore.issue(((Number) row.get("user_id")).longValue(), actualUsername, role);
            return R.ok().put("token", token).put("role", role).put("adminRole", adminRole).put("username", actualUsername);
        } catch (Exception ex) {
            return R.error(LOGIN_ERROR_MSG);
        }
    }

    /**
     * 用户注册：校验参数与唯一性后写入 {@code t_user}。
     */
    public R register(Map<String, Object> body) {
        String username = trim(body.get("username"));
        String phone = trim(body.get("phone"));
        String email = normalizeEmail(body.get("email"));
        String password = trim(body.get("password"));
        String idCard = trim(body.get("idCard"));
        int gender = GenderUtil.normalizeGender(body.get("gender"), idCard);
        if (username == null || phone == null || password == null || password.length() < 6) {
            return R.error("注册参数不合法（用户名/手机号/密码至少6位）");
        }
        if (email != null) {
            if (email.length() > 100) {
                return R.error("邮箱地址过长");
            }
            if (!isEmail(email)) {
                return R.error("邮箱格式不正确");
            }
        }
        try {
            List<Map<String, Object>> exists = jdbcTemplate.queryForList(
                "select user_id from t_user where username = ? or phone = ? limit 1",
                username, phone
            );
            if (!exists.isEmpty()) {
                return R.error("用户名或手机号已存在");
            }
            if (email != null) {
                List<Map<String, Object>> emailExists = jdbcTemplate.queryForList(
                    "select user_id from t_user where email = ? limit 1",
                    email
                );
                if (!emailExists.isEmpty()) {
                    return R.error("该邮箱已被注册");
                }
            }
            jdbcTemplate.update(
                "insert into t_user(username, phone, email, id_card, gender, password_hash, status, create_time, update_time) values(?,?,?,?,?,?,?,now(),now())",
                username, phone, email, idCard, gender, PasswordUtil.hashForStore(password), 1
            );
            return R.ok().put("msg", "注册成功，请登录");
        } catch (Exception ex) {
            return R.error("注册失败，请稍后重试");
        }
    }

    /**
     * 登出：作废 Token 并销毁 Session。
     */
    public R logout(HttpServletRequest request, String token) {
        tokenStore.revoke(token);
        request.getSession().invalidate();
        return R.ok();
    }

    /**
     * 发送找回密码验证码：验证码保存在进程内 {@code ConcurrentHashMap}，有过期时间；
     * 写入标准输出便于当前未接第三方通知通道时的排查；成功时响应携带 {@code debugCode}。
     */
    public R sendResetCode(Map<String, Object> body) {
        String identity = trim(body.get("identity"));
        if (identity == null) {
            return R.error("请输入用户名/手机号/邮箱");
        }
        Map<String, Object> user = findUserByLoginIdentity(identity);
        if (user != null && ((Number) user.get("status")).intValue() == 1) {
            String canonicalIdentity = canonicalIdentity(identity);
            String code = String.format("%06d", ThreadLocalRandom.current().nextInt(0, 1000000));
            long expireAt = System.currentTimeMillis() + RESET_CODE_TTL_MS;
            RESET_CODES.put(canonicalIdentity, new ResetCodeRecord(code, expireAt));
            System.out.printf("[RESET-CODE] identity=%s code=%s expireAt=%d%n", canonicalIdentity, code, expireAt);
            return R.ok().put("msg", "验证码已发送").put("debugCode", code);
        }
        return R.ok().put("msg", "验证码已发送");
    }

    /**
     * 校验验证码并重置密码。
     */
    public R resetPasswordByCode(Map<String, Object> body) {
        String identity = trim(body.get("identity"));
        String code = trim(body.get("code"));
        String newPassword = trim(body.get("newPassword"));
        if (identity == null || code == null || newPassword == null) {
            return R.error("请完整填写账号、验证码和新密码");
        }
        if (newPassword.length() < 6) {
            return R.error("新密码至少6位");
        }
        String canonicalIdentity = canonicalIdentity(identity);
        ResetCodeRecord record = RESET_CODES.get(canonicalIdentity);
        if (record == null) {
            return R.error("验证码不存在或已失效");
        }
        if (System.currentTimeMillis() > record.expireAtMillis) {
            RESET_CODES.remove(canonicalIdentity);
            return R.error("验证码已过期，请重新获取");
        }
        if (!record.code.equals(code)) {
            return R.error("验证码错误");
        }
        Map<String, Object> user = findUserByLoginIdentity(identity);
        if (user == null || ((Number) user.get("status")).intValue() != 1) {
            return R.error("账号不存在或不可用");
        }
        Long userId = ((Number) user.get("user_id")).longValue();
        jdbcTemplate.update(
            "update t_user set password_hash = ?, update_time = now() where user_id = ?",
            PasswordUtil.hashForStore(newPassword), userId
        );
        RESET_CODES.remove(canonicalIdentity);
        return R.ok().put("msg", "密码重置成功");
    }

    private String trim(Object value) {
        if (value == null) {
            return null;
        }
        String s = String.valueOf(value).trim();
        return s.isEmpty() ? null : s;
    }

    private String normalizeEmail(Object value) {
        String email = trim(value);
        return email == null ? null : email.toLowerCase();
    }

    private boolean isPhone(String identity) {
        return PHONE_PATTERN.matcher(identity).matches();
    }

    private boolean isEmail(String identity) {
        return EMAIL_PATTERN.matcher(identity).matches();
    }

    private Map<String, Object> findUserByLoginIdentity(String loginIdentity) {
        List<Map<String, Object>> byUsername = jdbcTemplate.queryForList(
            "select user_id, username, password_hash, status from t_user where username = ? limit 1",
            loginIdentity
        );
        if (!byUsername.isEmpty()) {
            return byUsername.get(0);
        }
        if (isPhone(loginIdentity)) {
            List<Map<String, Object>> byPhone = jdbcTemplate.queryForList(
                "select user_id, username, password_hash, status from t_user where phone = ? limit 1",
                loginIdentity
            );
            if (!byPhone.isEmpty()) {
                return byPhone.get(0);
            }
        }
        if (isEmail(loginIdentity)) {
            List<Map<String, Object>> byEmail = jdbcTemplate.queryForList(
                "select user_id, username, password_hash, status from t_user where lower(email) = ? limit 1",
                loginIdentity.toLowerCase()
            );
            if (!byEmail.isEmpty()) {
                return byEmail.get(0);
            }
        }
        return null;
    }

    private String canonicalIdentity(String identity) {
        return isEmail(identity) ? identity.toLowerCase() : identity;
    }

    private static final class ResetCodeRecord {
        private final String code;
        private final long expireAtMillis;

        private ResetCodeRecord(String code, long expireAtMillis) {
            this.code = code;
            this.expireAtMillis = expireAtMillis;
        }
    }
}
