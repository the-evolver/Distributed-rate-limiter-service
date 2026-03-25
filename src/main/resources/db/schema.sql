-- ============================================================
-- Distributed Rate Limiter - Database Schema
-- ============================================================

CREATE TABLE IF NOT EXISTS rate_limit_rules (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    rule_key        VARCHAR(255) NOT NULL COMMENT 'Unique identifier: api-key, user-id, ip, endpoint',
    rule_type       VARCHAR(50)  NOT NULL COMMENT 'KEY_BASED, IP_BASED, USER_BASED, ENDPOINT_BASED',
    algorithm       VARCHAR(50)  NOT NULL DEFAULT 'TOKEN_BUCKET' COMMENT 'TOKEN_BUCKET or SLIDING_WINDOW',
    max_requests    INT          NOT NULL COMMENT 'Maximum requests allowed in the window',
    window_seconds  INT          NOT NULL COMMENT 'Time window in seconds',
    burst_capacity  INT          NULL     COMMENT 'Max burst for token bucket (null = same as max_requests)',
    refill_rate     DOUBLE       NULL     COMMENT 'Tokens refilled per second for token bucket',
    enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
    description     VARCHAR(500) NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    UNIQUE KEY uk_rule_key_type (rule_key, rule_type),
    INDEX idx_rule_type (rule_type),
    INDEX idx_enabled (enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ─── Audit log for rate limit events ───
CREATE TABLE IF NOT EXISTS rate_limit_events (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    rule_key        VARCHAR(255) NOT NULL,
    client_ip       VARCHAR(45)  NULL,
    endpoint        VARCHAR(500) NULL,
    allowed         BOOLEAN      NOT NULL,
    remaining       INT          NULL,
    algorithm_used  VARCHAR(50)  NOT NULL,
    fallback_used   BOOLEAN      NOT NULL DEFAULT FALSE COMMENT 'TRUE if in-memory fallback was used',
    event_timestamp TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_rule_key_ts (rule_key, event_timestamp),
    INDEX idx_event_ts (event_timestamp)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ─── Seed default rules ───
INSERT INTO rate_limit_rules (rule_key, rule_type, algorithm, max_requests, window_seconds, burst_capacity, refill_rate, description)
VALUES
    ('default', 'ENDPOINT_BASED', 'TOKEN_BUCKET', 100, 60, 120, 1.67, 'Default rate limit: 100 req/min'),
    ('api-public', 'KEY_BASED', 'SLIDING_WINDOW', 50, 60, NULL, NULL, 'Public API: 50 req/min'),
    ('api-premium', 'KEY_BASED', 'TOKEN_BUCKET', 1000, 60, 1500, 16.67, 'Premium API: 1000 req/min with burst'),
    ('login', 'ENDPOINT_BASED', 'SLIDING_WINDOW', 5, 300, NULL, NULL, 'Login endpoint: 5 attempts per 5 min')
ON DUPLICATE KEY UPDATE updated_at = CURRENT_TIMESTAMP;
