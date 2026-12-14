package org.example.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 密码工具纯单元测试：不依赖 Spring 与数据库，保证 CI 在无 Docker 时仍有可执行用例。
 */
class PasswordUtilTest {

    @Test
    @DisplayName("明文存储时相等即匹配")
    void matchesPlainStored() {
        assertThat(PasswordUtil.matches("it_Passw0rd!", "it_Passw0rd!")).isTrue();
    }

    @Test
    @DisplayName("BCrypt 存储时仅正确明文匹配")
    void matchesBcryptStored() {
        String hash = PasswordUtil.hashForStore("secret");
        assertThat(PasswordUtil.matches("secret", hash)).isTrue();
        assertThat(PasswordUtil.matches("wrong", hash)).isFalse();
    }

    @Test
    @DisplayName("MD5 小写十六进制存储时与明文匹配")
    void matchesMd5HexStored() {
        String md5 = PasswordUtil.md5Hex("123456");
        assertThat(PasswordUtil.matches("123456", md5)).isTrue();
    }
}
