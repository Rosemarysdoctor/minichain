package com.minichain.user.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * PasswordUtil（BCrypt）单元测试
 */
class PasswordUtilTest {

    @Test
    @DisplayName("加密后为 BCrypt 格式（$2a$ 前缀），不含明文")
    void encodeProducesBcryptHash() {
        String hash = PasswordUtil.encode("admin123");
        assertNotNull(hash);
        assertTrue(hash.startsWith("$2a$") || hash.startsWith("$2b$"));
        assertFalse(hash.contains("admin123"));
        assertTrue(hash.length() >= 59);
    }

    @Test
    @DisplayName("同密码两次加密结果不同（随机加盐），但都能比对通过")
    void saltedHashBothMatch() {
        String h1 = PasswordUtil.encode("secret123");
        String h2 = PasswordUtil.encode("secret123");
        assertNotEquals(h1, h2);
        assertTrue(PasswordUtil.matches("secret123", h1));
        assertTrue(PasswordUtil.matches("secret123", h2));
    }

    @Test
    @DisplayName("错误密码比对失败")
    void wrongPasswordRejected() {
        String hash = PasswordUtil.encode("correct");
        assertFalse(PasswordUtil.matches("wrong", hash));
        assertFalse(PasswordUtil.matches("correct2", hash));
        assertFalse(PasswordUtil.matches("", hash));
    }

    @Test
    @DisplayName("schema.sql 中 admin 的初始化哈希可与 admin123 比对通过")
    void schemaAdminHashMatches() {
        // sql/schema.sql 中的初始化哈希
        String schemaHash = "$2a$10$BT2k2XiuUY8n0MPyWgBbceu.pJt51UCQjjQRbQoKhdS4vgrp1.Ml6";
        assertTrue(PasswordUtil.matches("admin123", schemaHash));
        assertFalse(PasswordUtil.matches("admin124", schemaHash));
    }

    @Test
    @DisplayName("null 输入安全返回 false，不抛异常")
    void nullSafe() {
        assertFalse(PasswordUtil.matches(null, "hash"));
        assertFalse(PasswordUtil.matches("raw", null));
    }
}
