package com.minichain.inventory.util;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Redis 分布式锁工具（SETNX + Lua 释放）
 * <p>
 * 加锁：SET key value NX EX timeout（value 用唯一 token，防止误删他人的锁）；
 * 释放：Lua 脚本原子校验 value 一致才 DEL。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DistributedLockUtil {

    private static final String LOCK_PREFIX = "lock:";

    private final StringRedisTemplate redisTemplate;

    /** Lua：value 匹配才删除，保证只释放自己持有的锁 */
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                    "return redis.call('del', KEYS[1]) " +
                    "else return 0 end", Long.class);

    /**
     * 尝试加锁（不阻塞）
     *
     * @return 获锁成功返回锁 token（用于解锁），失败返回 null
     */
    public String tryLock(String key, Duration timeout) {
        String token = UUID.randomUUID().toString();
        Boolean ok = redisTemplate.opsForValue()
                .setIfAbsent(LOCK_PREFIX + key, token, timeout);
        return Boolean.TRUE.equals(ok) ? token : null;
    }

    /**
     * 阻塞式加锁：自旋重试直到成功或超时
     */
    public String lock(String key, Duration timeout, Duration waitTime) {
        long deadline = System.currentTimeMillis() + waitTime.toMillis();
        while (System.currentTimeMillis() < deadline) {
            String token = tryLock(key, timeout);
            if (token != null) {
                return token;
            }
            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return null;
    }

    /**
     * 释放锁（Lua 原子校验 token）
     */
    public boolean unlock(String key, String token) {
        if (token == null) {
            return false;
        }
        Long result = redisTemplate.execute(UNLOCK_SCRIPT,
                List.of(LOCK_PREFIX + key), token);
        return result != null && result == 1;
    }
}
