package com.ratelimiter.exception;

import com.ratelimiter.dto.RateLimitDTOs.RateLimitResult;
import lombok.Getter;

/**
 * Thrown when a rate limit is exceeded.
 * Contains the full rate limit result for response headers.
 */
@Getter
public class RateLimitExceededException extends RuntimeException {

    private final RateLimitResult result;
    private final String customMessage;

    public RateLimitExceededException(RateLimitResult result, String customMessage) {
        super(customMessage);
        this.result = result;
        this.customMessage = customMessage;
    }

    public RateLimitExceededException(RateLimitResult result) {
        this(result, "Rate limit exceeded. Please try again later.");
    }
}
