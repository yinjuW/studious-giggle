package org.example.auth;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内 Token 存储：签发随机令牌、校验过期、登出撤销；不依赖外部会话存储。
 * 应用重启后映射清空，已签发令牌全部失效，适用于单机部署或开发/测试环境。
 */
@Component
public class TokenStore {
    private static final long EXPIRE_HOURS = 12;
    private final Map<String, TokenUser> store = new ConcurrentHashMap<>();

    /** 生成随机 token 并记录用户与过期时间 */
    public String issue(Long userId, String username, String role) {
        String token = UUID.randomUUID().toString().replace("-", "");
        store.put(token, new TokenUser(userId, username, role, LocalDateTime.now().plusHours(EXPIRE_HOURS)));
        return token;
    }

    /** 无效或过期返回 null，并清理过期条目 */
    public TokenUser validate(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        TokenUser tokenUser = store.get(token);
        if (tokenUser == null || tokenUser.expireAt().isBefore(LocalDateTime.now())) {
            store.remove(token);
            return null;
        }
        return tokenUser;
    }

    /** 登出时移除 token */
    public void revoke(String token) {
        if (token != null) {
            store.remove(token);
        }
    }

    /** Token 解析后的用户快照 */
    public record TokenUser(Long userId, String username, String role, LocalDateTime expireAt) {
    }
}

