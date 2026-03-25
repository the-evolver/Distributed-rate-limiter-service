-- ============================================================
-- Sliding Window Log Algorithm - Atomic Lua Script
-- ============================================================
-- KEYS[1] = rate limit key (e.g., "rl:sliding:user:123")
-- ARGV[1] = max requests in window
-- ARGV[2] = window size in milliseconds
-- ARGV[3] = current timestamp (epoch millis)
-- ARGV[4] = unique request ID (to prevent duplicates)
-- ARGV[5] = TTL in seconds for the key
--
-- Returns: {allowed (0/1), remaining_requests, retry_after_ms}
-- ============================================================

local key = KEYS[1]
local max_requests = tonumber(ARGV[1])
local window_ms = tonumber(ARGV[2])
local now = tonumber(ARGV[3])
local request_id = ARGV[4]
local ttl = tonumber(ARGV[5])

-- Define the window boundaries
local window_start = now - window_ms

-- Remove all entries outside the current window
redis.call('ZREMRANGEBYSCORE', key, '-inf', window_start)

-- Count current requests in the window
local current_count = redis.call('ZCARD', key)

local allowed = 0
local remaining = math.max(0, max_requests - current_count)
local retry_after = 0

if current_count < max_requests then
    -- Allow: add this request to the sorted set
    -- Score = timestamp, Member = unique request ID
    redis.call('ZADD', key, now, request_id)
    allowed = 1
    remaining = max_requests - current_count - 1
else
    -- Deny: calculate when the oldest entry will expire
    local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
    if #oldest >= 2 then
        local oldest_timestamp = tonumber(oldest[2])
        retry_after = math.max(0, (oldest_timestamp + window_ms) - now)
    end
end

-- Set TTL (window + buffer)
redis.call('EXPIRE', key, ttl)

return {allowed, remaining, retry_after}
