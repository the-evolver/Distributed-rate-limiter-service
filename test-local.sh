#!/bin/bash
# ============================================================
# Distributed Rate Limiter - Local Test Script
# ============================================================
# Usage: ./test-local.sh
# Requires: curl, jq (optional but recommended)
# ============================================================

BASE_URL="http://localhost:8080/api"
PASS=0
FAIL=0
TOTAL=0

# Colors
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
NC='\033[0m'

header() {
    echo ""
    echo -e "${CYAN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
    echo -e "${CYAN}  $1${NC}"
    echo -e "${CYAN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
}

test_endpoint() {
    local name="$1"
    local method="$2"
    local url="$3"
    local expected_status="$4"
    local body="$5"
    TOTAL=$((TOTAL + 1))

    if [ -n "$body" ]; then
        response=$(curl -s -o /tmp/resp_body -w "%{http_code}" -X "$method" "$url" \
            -H "Content-Type: application/json" \
            -H "X-API-Key: test-key-123" \
            -d "$body" 2>/dev/null)
    else
        response=$(curl -s -o /tmp/resp_body -w "%{http_code}" -X "$method" "$url" \
            -H "X-API-Key: test-key-123" 2>/dev/null)
    fi

    body_content=$(cat /tmp/resp_body 2>/dev/null)

    if [ "$response" == "$expected_status" ]; then
        echo -e "  ${GREEN}✓ PASS${NC} [$response] $name"
        PASS=$((PASS + 1))
    else
        echo -e "  ${RED}✗ FAIL${NC} [$response ≠ $expected_status] $name"
        echo -e "    Response: $(echo "$body_content" | head -c 200)"
        FAIL=$((FAIL + 1))
    fi
}

test_rate_limit_burst() {
    local name="$1"
    local url="$2"
    local limit="$3"
    local method="${4:-GET}"
    local body="$5"
    TOTAL=$((TOTAL + 1))

    echo -e "  ${YELLOW}→ Sending $((limit + 2)) rapid requests to test rate limiting...${NC}"

    local denied=0
    for i in $(seq 1 $((limit + 2))); do
        if [ -n "$body" ]; then
            status=$(curl -s -o /dev/null -w "%{http_code}" -X "$method" "$url" \
                -H "Content-Type: application/json" -d "$body" 2>/dev/null)
        else
            status=$(curl -s -o /dev/null -w "%{http_code}" -X "$method" "$url" 2>/dev/null)
        fi
        if [ "$status" == "429" ]; then
            denied=$((denied + 1))
        fi
    done

    if [ $denied -gt 0 ]; then
        echo -e "  ${GREEN}✓ PASS${NC} Rate limit triggered: $denied/$((limit + 2)) requests were denied (429)"
        PASS=$((PASS + 1))
    else
        echo -e "  ${RED}✗ FAIL${NC} Rate limit NOT triggered after $((limit + 2)) requests"
        FAIL=$((FAIL + 1))
    fi
}

# ─── 1. System Health ───
header "1. System Health & Status"
test_endpoint "System status" "GET" "$BASE_URL/v1/status" "200"
test_endpoint "Health check" "GET" "$BASE_URL/v1/status/health" "200"
test_endpoint "Spring Actuator health" "GET" "http://localhost:8080/api/actuator/health" "200"

# ─── 2. Rule Management CRUD ───
header "2. Rule Management (CRUD)"
test_endpoint "List all rules" "GET" "$BASE_URL/v1/rules" "200"

# Create a new rule
test_endpoint "Create new rule" "POST" "$BASE_URL/v1/rules" "201" \
    '{"ruleKey":"test-crud","ruleType":"ENDPOINT_BASED","algorithm":"TOKEN_BUCKET","maxRequests":50,"windowSeconds":60,"description":"Test rule"}'

test_endpoint "Get rule by ID" "GET" "$BASE_URL/v1/rules/1" "200"

# ─── 3. Token Bucket Demo ───
header "3. Token Bucket Algorithm (GET /v1/demo/public)"
test_endpoint "First request (should pass)" "GET" "$BASE_URL/v1/demo/public" "200"

echo ""
echo -e "  ${YELLOW}→ Testing burst behavior (10 req/min limit)...${NC}"
test_rate_limit_burst "Token Bucket burst test" "$BASE_URL/v1/demo/public" 10

# ─── 4. Sliding Window Demo ───
header "4. Sliding Window Algorithm (POST /v1/demo/login)"
test_endpoint "First login attempt" "POST" "$BASE_URL/v1/demo/login" "200" '{"username":"test"}'

echo ""
echo -e "  ${YELLOW}→ Testing sliding window (5 req/5min limit)...${NC}"
test_rate_limit_burst "Sliding Window burst test" "$BASE_URL/v1/demo/login" 5 "POST" '{"username":"test"}'

# ─── 5. API Key Based Limiting ───
header "5. API Key Based Limiting (GET /v1/demo/premium)"
test_endpoint "Premium with API key" "GET" "$BASE_URL/v1/demo/premium" "200"

# ─── 6. Programmatic Check ───
header "6. Programmatic Rate Limit Check"
test_endpoint "Programmatic check" "GET" "$BASE_URL/v1/demo/programmatic?key=manual-test" "200"

# ─── 7. Rate Limit Headers ───
header "7. Verify Rate Limit Response Headers"
echo -e "  ${YELLOW}→ Checking response headers...${NC}"
TOTAL=$((TOTAL + 1))
headers=$(curl -s -I -X GET "$BASE_URL/v1/demo/public" \
    -H "X-API-Key: header-test" 2>/dev/null)

if echo "$headers" | grep -qi "X-RateLimit"; then
    echo -e "  ${GREEN}✓ PASS${NC} Rate limit headers present in response"
    echo "$headers" | grep -i "X-RateLimit" | sed 's/^/    /'
    PASS=$((PASS + 1))
else
    echo -e "  ${RED}✗ FAIL${NC} Rate limit headers missing"
    FAIL=$((FAIL + 1))
fi

# ─── 8. Admin Operations ───
header "8. Admin Operations"
test_endpoint "Refresh rule cache" "POST" "$BASE_URL/v1/status/cache/refresh" "200"
test_endpoint "Reset fallback counters" "POST" "$BASE_URL/v1/status/fallback/reset" "200"

# ─── Summary ───
header "TEST SUMMARY"
echo ""
echo -e "  Total:  $TOTAL"
echo -e "  ${GREEN}Passed: $PASS${NC}"
echo -e "  ${RED}Failed: $FAIL${NC}"
echo ""

if [ $FAIL -eq 0 ]; then
    echo -e "  ${GREEN}🎉 ALL TESTS PASSED!${NC}"
else
    echo -e "  ${RED}⚠  $FAIL test(s) failed${NC}"
fi
echo ""
