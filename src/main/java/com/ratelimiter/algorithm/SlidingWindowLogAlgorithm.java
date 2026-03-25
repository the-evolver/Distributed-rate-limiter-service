package com.ratelimiter.algorithm;

import com.ratelimiter.dto.RateLimitDTOs.RateLimitResult;
import com.ratelimiter.entity.RateLimitRule;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
public class SlidingWindowLogAlgorithm implements RateLimitAlgorithm {

    private final RedisTemplate<String, String> redisTemplate;
    private DefaultRedisScript<List> luaScript;

    private static final String KEY_PREFIX = "rl:sliding:";

    public SlidingWindowLogAlgorithm(RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @PostConstruct
    public void init() {
        luaScript = new DefaultRedisScript<>();
        luaScript.setScriptSource(new ResourceScriptSource(new ClassPathResource("scripts/sliding_window.lua")));
        luaScript.setResultType(List.class);
        log.info("Sliding Window Log Lua script loaded successfully");
    }

    @Override
    @SuppressWarnings("unchecked")
    public RateLimitResult tryAcquire(String key, RateLimitRule rule) {
        String redisKey = KEY_PREFIX + key;
        long nowMillis = System.currentTimeMillis();
        long windowMs = rule.getWindowSeconds() * 1000L;
        String requestId = nowMillis + ":" + UUID.randomUUID().toString().substring(0, 8);
        int ttl = rule.getWindowSeconds() * 2;

        try {
            List<Long> result = redisTemplate.execute(
                    luaScript,
                    Collections.singletonList(redisKey),
                    String.valueOf(rule.getMaxRequests()),
                    String.valueOf(windowMs),
                    String.valueOf(nowMillis),
                    requestId,
                    String.valueOf(ttl)
            );

            if (result == null || result.size() < 3) {
                log.error("Unexpected Lua script result for key: {}", key);
                return buildFailsafe(key);
            }

            boolean allowed = result.get(0) == 1L;
            int remaining = result.get(1).intValue();
            long retryAfterMs = result.get(2);

            log.debug("SlidingWindow [{}]: allowed={}, remaining={}, retryAfter={}ms",
                    key, allowed, remaining, retryAfterMs);

            return RateLimitResult.builder()
                    .allowed(allowed)
                    .remaining(remaining)
                    .retryAfterMs(retryAfterMs)
                    .algorithm("SLIDING_WINDOW")
                    .fallbackUsed(false)
                    .key(key)
                    .build();

        } catch (Exception e) {
            log.error("Redis error in SlidingWindow for key [{}]: {}", key, e.getMessage());
            throw e;
        }
    }

    @Override
    public RateLimitRule.Algorithm getAlgorithmType() {
        return RateLimitRule.Algorithm.SLIDING_WINDOW;
    }

    private RateLimitResult buildFailsafe(String key) {
        return RateLimitResult.builder()
                .allowed(true)
                .remaining(-1)
                .retryAfterMs(0)
                .algorithm("SLIDING_WINDOW")
                .fallbackUsed(false)
                .key(key)
                .build();
    }
}
