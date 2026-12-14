package org.example.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * 密码哈希工具：兼容历史库中已存的 MD5 小写 32 位十六进制摘要；新写入默认使用 BCrypt。
 */
public final class PasswordUtil {
    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder();

    private PasswordUtil() {
    }

    public static String md5Hex(String plain) {
        if (plain == null) {
            return "";
        }
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(plain.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 not available", e);
        }
    }

    /**
     * 校验：支持库中存明文（不推荐）或 MD5 小写十六进制。
     */
    public static boolean matches(String plainPassword, String storedPasswordHash) {
        if (plainPassword == null || storedPasswordHash == null) {
            return false;
        }
        if (isBcryptHash(storedPasswordHash)) {
            return BCRYPT.matches(plainPassword, storedPasswordHash.trim());
        }
        if (plainPassword.equals(storedPasswordHash)) {
            return true;
        }
        return md5Hex(plainPassword).equalsIgnoreCase(storedPasswordHash.trim());
    }

    /** 新写入密码默认使用 BCrypt。 */
    public static String hashForStore(String plainPassword) {
        return BCRYPT.encode(plainPassword == null ? "" : plainPassword);
    }

    public static boolean isBcryptHash(String storedPasswordHash) {
        if (storedPasswordHash == null) return false;
        String hash = storedPasswordHash.trim();
        return hash.startsWith("$2a$") || hash.startsWith("$2b$") || hash.startsWith("$2y$");
    }
}
