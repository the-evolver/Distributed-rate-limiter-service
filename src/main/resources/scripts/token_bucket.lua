-- ============================================================
-- Token Bucket Algorithm - Atomic Lua Script
-- ============================================================
-- KEYS[1] = rate limit key (e.g., "rl:token:user:123")
-- ARGV[1] = bucket capacity (max tokens)
-- ARGV[2] = refill rate (tokens per second)
-- ARGV[3] = current timestamp (epoch millis)
-- ARGV[4] = requested tokens (usually 1)
-- ARGV[5] = TTL in seconds for the key
--
-- Returns: {allowed (0/1), remaining_tokens, retry_after_ms}
-- ============================================================

local key = KEYS[1]
local capacity = tonumber(ARGV[1])
local refill_rate = tonumber(ARGV[2])
local now = tonumber(ARGV[3])
local requested = tonumber(ARGV[4])
local ttl = tonumber(ARGV[5])

-- Get current bucket state
local bucket = redis.call('HMGET', key, 'tokens', 'last_refill')
local tokens = tonumber(bucket[1])
local last_refill = tonumber(bucket[2])

-- Initialize bucket if it doesn't exist
if tokens == nil then
    tokens = capacity
    last_refill = now
end

-- Calculate tokens to add based on elapsed time
local elapsed_ms = math.max(0, now - last_refill)
local elapsed_seconds = elapsed_ms / 1000.0
local new_tokens = elapsed_seconds * refill_rate

-- Refill tokens (capped at capacity)
tokens = math.min(capacity, tokens + new_tokens)

-- Check if request can be allowed
local allowed = 0
local remaining = math.floor(tokens)
local retry_after = 0

if tokens >= requested then
    -- Allow: decrement tokens
    tokens = tokens - requested
    allowed = 1
    remaining = math.floor(tokens)
else
    -- Deny: calculate retry-after
    local tokens_needed = requested - tokens
    retry_after = math.ceil((tokens_needed / refill_rate) * 1000)
end

-- Persist state atomically
redis.call('HMSET', key, 'tokens', tostring(tokens), 'last_refill', tostring(now))
redis.call('EXPIRE', key, ttl)

return {allowed, remaining, retry_after}
