package com.ratelimiter.aop;

import com.ratelimiter.annotation.RateLimit;
import com.ratelimiter.dto.RateLimitDTOs.RateLimitResult;
import com.ratelimiter.entity.RateLimitRule;
import com.ratelimiter.exception.RateLimitExceededException;
import com.ratelimiter.resolver.RateLimitKeyResolver;
import com.ratelimiter.service.RateLimiterService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * AOP Aspect that intercepts methods annotated with @RateLimit.
 *
 * Flow:
 * 1. Extract annotation parameters
 * 2. Resolve the rate limit key (IP, user, API key, etc.)
 * 3. Build a rule from annotation (or let service find DB rule)
 * 4. Delegate to RateLimiterService
 * 5. If denied → throw RateLimitExceededException (→ 429)
 * 6. If allowed → proceed with method, add rate limit headers to response
 */
@Aspect
@Component
@Order(1) // Execute before other aspects
@Slf4j
@RequiredArgsConstructor
public class RateLimitAspect {

    private final RateLimiterService rateLimiterService;
    private final RateLimitKeyResolver keyResolver;

    @Around("@annotation(rateLimit)")
    public Object enforce(ProceedingJoinPoint joinPoint, RateLimit rateLimit) throws Throwable {
        // 1. Resolve the key
        String resolvedKey = keyResolver.resolve(rateLimit);
        String methodName = ((MethodSignature) joinPoint.getSignature()).getMethod().getName();

        log.debug("Rate limit check: method={}, key={}, limit={}/{}s, algo={}",
                methodName, resolvedKey, rateLimit.limit(), rateLimit.windowSeconds(), rateLimit.algorithm());

        // 2. Build rule from annotation values
        RateLimitRule annotationRule = RateLimitRule.builder()
                .ruleKey(rateLimit.key())
                .algorithm(rateLimit.algorithm())
                .maxRequests(rateLimit.limit())
                .windowSeconds(rateLimit.windowSeconds())
                .burstCapacity(rateLimit.burstCapacity() > 0 ? rateLimit.burstCapacity() : rateLimit.limit())
                .refillRate((double) rateLimit.limit() / rateLimit.windowSeconds())
                .enabled(true)
                .build();

        // 3. Check rate limit (service handles DB override, circuit breaker, fallback)
        RateLimitResult result;
        if (rateLimit.useDbRule()) {
            result = rateLimiterService.checkRateLimit(resolvedKey, annotationRule);
        } else {
            result = rateLimiterService.checkRateLimit(resolvedKey, annotationRule);
        }

        // 4. Add rate limit headers to response
        addRateLimitHeaders(result, rateLimit.limit());

        // 5. Allow or deny
        if (!result.isAllowed()) {
            log.info("Rate limit EXCEEDED: method={}, key={}, remaining={}, retryAfter={}ms",
                    methodName, resolvedKey, result.getRemaining(), result.getRetryAfterMs());
            throw new RateLimitExceededException(result, rateLimit.message());
        }

        log.debug("Rate limit ALLOWED: method={}, key={}, remaining={}",
                methodName, resolvedKey, result.getRemaining());

        // 6. Proceed with the original method
        return joinPoint.proceed();
    }

    /**
     * Add standard rate limit headers to the HTTP response.
     */
    private void addRateLimitHeaders(RateLimitResult result, int limit) {
        try {
            ServletRequestAttributes attrs =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                HttpServletResponse response = attrs.getResponse();
                if (response != null) {
                    response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
                    response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, result.getRemaining())));
                    response.setHeader("X-RateLimit-Algorithm", result.getAlgorithm());

                    if (result.isFallbackUsed()) {
                        response.setHeader("X-RateLimit-Fallback", "true");
                    }

                    if (!result.isAllowed()) {
                        response.setHeader("Retry-After",
                                String.valueOf(Math.max(1, result.getRetryAfterMs() / 1000)));
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Could not set rate limit headers: {}", e.getMessage());
        }
    }
}
