-- ============================================================
-- Distributed Rate Limiter - PostgreSQL Schema
-- ============================================================
-- Use this for Render / Fly.io (which use PostgreSQL)
-- With JPA ddl-auto:update, tables are auto-created.
-- Run this only for seed data on first deploy.
-- ============================================================

INSERT INTO rate_limit_rules (rule_key, rule_type, algorithm, max_requests, window_seconds, burst_capacity, refill_rate, enabled, description, created_at, updated_at)
VALUES
    ('default', 'ENDPOINT_BASED', 'TOKEN_BUCKET', 100, 60, 120, 1.67, true, 'Default rate limit: 100 req/min', NOW(), NOW()),
    ('api-public', 'KEY_BASED', 'SLIDING_WINDOW', 50, 60, NULL, NULL, true, 'Public API: 50 req/min', NOW(), NOW()),
    ('api-premium', 'KEY_BASED', 'TOKEN_BUCKET', 1000, 60, 1500, 16.67, true, 'Premium API: 1000 req/min with burst', NOW(), NOW()),
    ('login', 'ENDPOINT_BASED', 'SLIDING_WINDOW', 5, 300, NULL, NULL, true, 'Login endpoint: 5 attempts per 5 min', NOW(), NOW())
ON CONFLICT DO NOTHING;
