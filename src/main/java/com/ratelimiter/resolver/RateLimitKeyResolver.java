package com.ratelimiter.resolver;

import com.ratelimiter.annotation.RateLimit;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.security.Principal;

/**
 * Resolves the actual rate limit key based on the KeyType strategy.
 * Supports IP, User, API Key, Static, and Combined resolution.
 */
@Slf4j
@Component
public class RateLimitKeyResolver {

    private static final String API_KEY_HEADER = "X-API-Key";
    private static final String FORWARDED_FOR_HEADER = "X-Forwarded-For";
    private static final String REAL_IP_HEADER = "X-Real-IP";

    /**
     * Resolve the complete rate limit key based on annotation config.
     */
    public String resolve(RateLimit annotation) {
        String baseKey = annotation.key();
        RateLimit.KeyType keyType = annotation.keyType();

        return switch (keyType) {
            case STATIC -> baseKey;
            case IP -> baseKey + ":" + resolveClientIp();
            case USER -> baseKey + ":" + resolveUserId();
            case API_KEY -> baseKey + ":" + resolveApiKey();
            case COMBINED -> baseKey + ":" + resolveCombinedKey();
        };
    }

    /**
     * Resolve client IP, respecting proxy headers.
     */
    public String resolveClientIp() {
        HttpServletRequest request = getCurrentRequest();
        if (request == null) return "unknown";

        // Check proxy headers in order of priority
        String ip = request.getHeader(FORWARDED_FOR_HEADER);
        if (ip != null && !ip.isBlank()) {
            // X-Forwarded-For can contain multiple IPs; take the first (original client)
            ip = ip.split(",")[0].trim();
            if (!ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) return ip;
        }

        ip = request.getHeader(REAL_IP_HEADER);
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) return ip;

        return request.getRemoteAddr();
    }

    /**
     * Resolve authenticated user ID.
     */
    public String resolveUserId() {
        HttpServletRequest request = getCurrentRequest();
        if (request == null) return "anonymous";

        Principal principal = request.getUserPrincipal();
        if (principal != null) {
            return principal.getName();
        }

        // Fallback: check for custom user ID header
        String userId = request.getHeader("X-User-Id");
        if (userId != null && !userId.isBlank()) {
            return userId;
        }

        return "anonymous";
    }

    /**
     * Resolve API key from request header.
     */
    public String resolveApiKey() {
        HttpServletRequest request = getCurrentRequest();
        if (request == null) return "no-key";

        String apiKey = request.getHeader(API_KEY_HEADER);
        if (apiKey != null && !apiKey.isBlank()) {
            return apiKey;
        }

        // Fallback: check query parameter
        String queryKey = request.getParameter("api_key");
        return (queryKey != null && !queryKey.isBlank()) ? queryKey : "no-key";
    }

    /**
     * Combined key: endpoint + IP (or user if authenticated).
     */
    private String resolveCombinedKey() {
        HttpServletRequest request = getCurrentRequest();
        if (request == null) return "unknown";

        String identity = resolveUserId();
        if ("anonymous".equals(identity)) {
            identity = resolveClientIp();
        }

        String method = request.getMethod();
        String path = request.getRequestURI();

        return method + ":" + path + ":" + identity;
    }

    private HttpServletRequest getCurrentRequest() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            return attrs != null ? attrs.getRequest() : null;
        } catch (Exception e) {
            log.warn("Could not resolve current HTTP request: {}", e.getMessage());
            return null;
        }
    }
}
