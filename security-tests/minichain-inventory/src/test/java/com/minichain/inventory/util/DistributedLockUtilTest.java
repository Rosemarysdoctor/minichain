package com.minichain.inventory.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * DistributedLockUtil 单元测试（Mockito 全 Mock Redis）
 * 验证：SETNX 语义、唯一 token、Lua 原子释放、阻塞重试。
 */
class DistributedLockUtilTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOps;
    private DistributedLockUtil lockUtil;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOps = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        lockUtil = new DistributedLockUtil(redisTemplate);
    }

    @Test
    @DisplayName("tryLock 成功：SETNX 返回 true 时获得非空 token")
    void tryLockSuccess() {
        when(valueOps.setIfAbsent(eq("lock:sku-1"), anyString(), any(Duration.class)))
                .thenReturn(true);

        String token = lockUtil.tryLock("sku-1", Duration.ofSeconds(10));

        assertNotNull(token);
        assertFalse(token.isBlank());
        verify(valueOps).setIfAbsent(eq("lock:sku-1"), eq(token), eq(Duration.ofSeconds(10)));
    }

    @Test
    @DisplayName("tryLock 失败：锁被占用（SETNX false）返回 null，不会误报成功")
    void tryLockFailsWhenHeld() {
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenReturn(false);

        assertNull(lockUtil.tryLock("sku-1", Duration.ofSeconds(10)));
    }

    @Test
    @DisplayName("每次加锁 token 唯一（UUID），保证释放时不会误删他人锁")
    void lockTokensAreUnique() {
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenReturn(true);

        String t1 = lockUtil.tryLock("sku-1", Duration.ofSeconds(10));
        String t2 = lockUtil.tryLock("sku-1", Duration.ofSeconds(10));

        assertNotNull(t1);
        assertNotNull(t2);
        assertNotEquals(t1, t2);
    }

    @Test
    @DisplayName("lock 阻塞重试：前几次失败后最终获锁成功")
    void lockRetriesUntilSuccess() {
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenReturn(false)
                .thenReturn(false)
                .thenReturn(true);

        String token = lockUtil.lock("sku-1", Duration.ofSeconds(10), Duration.ofSeconds(5));

        assertNotNull(token);
        verify(valueOps, times(3)).setIfAbsent(anyString(), anyString(), any(Duration.class));
    }

    @Test
    @DisplayName("lock 超时未获锁：返回 null（调用方据此拒绝超卖风险操作）")
    void lockTimesOut() {
        when(valueOps.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenReturn(false);

        String token = lockUtil.lock("sku-1", Duration.ofSeconds(10), Duration.ofMillis(200));

        assertNull(token);
    }

    @Test
    @DisplayName("unlock 成功：Lua 脚本返回 1 视为释放成功")
    @SuppressWarnings({"unchecked", "rawtypes"})
    void unlockSuccess() {
        when(redisTemplate.execute(any(DefaultRedisScript.class), anyList(), any(String.class)))
                .thenReturn(1L);

        assertTrue(lockUtil.unlock("sku-1", "token-abc"));
    }

    @Test
    @DisplayName("unlock 失败：token 不匹配（Lua 返回 0）视为未释放，保护他人锁")
    @SuppressWarnings({"unchecked", "rawtypes"})
    void unlockFailsOnTokenMismatch() {
        when(redisTemplate.execute(any(DefaultRedisScript.class), anyList(), any(String.class)))
                .thenReturn(0L);

        assertFalse(lockUtil.unlock("sku-1", "wrong-token"));
    }

    @Test
    @DisplayName("unlock 参数为空：直接返回 false，不触碰 Redis")
    void unlockNullTokenSafe() {
        assertFalse(lockUtil.unlock("sku-1", null));
        verify(redisTemplate, never()).execute(any(DefaultRedisScript.class), anyList(), any(String.class));
    }
}
