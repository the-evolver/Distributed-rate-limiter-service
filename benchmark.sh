#!/bin/bash
# ============================================================
# Distributed Rate Limiter - Load Test / Benchmark
# ============================================================
# Tests throughput and p99 latency under concurrent load.
# Requires: wrk (brew install wrk / apt install wrk)
#           or falls back to curl-based test
# ============================================================

BASE_URL="http://localhost:8080/api"
CYAN='\033[0;36m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
RED='\033[0;31m'
NC='\033[0m'

echo ""
echo -e "${CYAN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
echo -e "${CYAN}  Distributed Rate Limiter - Benchmark Suite${NC}"
echo -e "${CYAN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
echo ""

# ─── Pre-check ───
if ! curl -s "$BASE_URL/v1/status/health" > /dev/null 2>&1; then
    echo -e "${RED}✗ Application is not running at $BASE_URL${NC}"
    echo "  Start with: ./start.sh"
    exit 1
fi
echo -e "${GREEN}✓ Application is running${NC}"
echo ""

# ─── Create a high-limit rule for benchmarking ───
echo -e "${YELLOW}Creating high-limit benchmark rule (50000 req/min)...${NC}"
curl -s -X POST "$BASE_URL/v1/rules" \
  -H "Content-Type: application/json" \
  -d '{
    "ruleKey": "benchmark",
    "ruleType": "ENDPOINT_BASED",
    "algorithm": "TOKEN_BUCKET",
    "maxRequests": 50000,
    "windowSeconds": 60,
    "burstCapacity": 60000,
    "refillRate": 833.33,
    "description": "Benchmark rule"
  }' > /dev/null 2>&1
echo -e "${GREEN}✓ Rule created${NC}"
echo ""

# ─── Benchmark with wrk if available ───
if command -v wrk &> /dev/null; then
    echo -e "${CYAN}═══ wrk Benchmark (10 threads, 100 connections, 30s) ═══${NC}"
    echo ""

    echo -e "${YELLOW}Test 1: Programmatic check endpoint${NC}"
    wrk -t10 -c100 -d30s "$BASE_URL/v1/demo/programmatic?key=benchmark"

    echo ""
    echo -e "${YELLOW}Test 2: Status endpoint (no rate limiting)${NC}"
    wrk -t10 -c100 -d10s "$BASE_URL/v1/status/health"

    echo ""
    echo -e "${YELLOW}Test 3: High concurrency burst (200 connections)${NC}"
    wrk -t12 -c200 -d15s --latency "$BASE_URL/v1/demo/programmatic?key=benchmark"

else
    echo -e "${YELLOW}wrk not found. Running curl-based concurrent test...${NC}"
    echo -e "${YELLOW}(Install wrk for proper benchmarking: apt install wrk / brew install wrk)${NC}"
    echo ""

    # ─── Curl-based concurrent test ───
    TOTAL=500
    CONCURRENCY=50
    SUCCESS=0
    DENIED=0
    ERRORS=0
    START_TIME=$(date +%s%N)

    echo -e "${CYAN}Sending $TOTAL requests with $CONCURRENCY concurrency...${NC}"

    for batch in $(seq 1 $((TOTAL / CONCURRENCY))); do
        for i in $(seq 1 $CONCURRENCY); do
            (
                status=$(curl -s -o /dev/null -w "%{http_code}" \
                    "$BASE_URL/v1/demo/programmatic?key=benchmark-curl-$batch" 2>/dev/null)
                echo "$status" >> /tmp/benchmark_results.txt
            ) &
        done
        wait
    done

    END_TIME=$(date +%s%N)
    ELAPSED_MS=$(( (END_TIME - START_TIME) / 1000000 ))

    if [ -f /tmp/benchmark_results.txt ]; then
        SUCCESS=$(grep -c "200" /tmp/benchmark_results.txt 2>/dev/null || echo 0)
        DENIED=$(grep -c "429" /tmp/benchmark_results.txt 2>/dev/null || echo 0)
        ERRORS=$(grep -cv -E "200|429" /tmp/benchmark_results.txt 2>/dev/null || echo 0)
        rm /tmp/benchmark_results.txt
    fi

    TOTAL_ACTUAL=$((SUCCESS + DENIED + ERRORS))
    if [ $ELAPSED_MS -gt 0 ]; then
        RPS=$(( TOTAL_ACTUAL * 1000 / ELAPSED_MS ))
    else
        RPS=0
    fi

    echo ""
    echo -e "${CYAN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
    echo -e "${CYAN}  BENCHMARK RESULTS${NC}"
    echo -e "${CYAN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
    echo ""
    echo -e "  Total Requests:  $TOTAL_ACTUAL"
    echo -e "  Elapsed:         ${ELAPSED_MS}ms"
    echo -e "  Throughput:      ${GREEN}~${RPS} req/sec${NC}"
    echo -e "  Allowed (200):   ${GREEN}$SUCCESS${NC}"
    echo -e "  Denied (429):    ${YELLOW}$DENIED${NC}"
    echo -e "  Errors:          ${RED}$ERRORS${NC}"
    echo ""
fi

# ─── Latency test ───
echo ""
echo -e "${CYAN}═══ Latency Test (single-threaded, 100 requests) ═══${NC}"
echo ""

LATENCIES=()
for i in $(seq 1 100); do
    lat=$(curl -s -o /dev/null -w "%{time_total}" "$BASE_URL/v1/demo/programmatic?key=latency-test" 2>/dev/null)
    lat_ms=$(echo "$lat * 1000" | bc 2>/dev/null || echo "0")
    LATENCIES+=("$lat_ms")
done

# Sort and calculate percentiles
printf '%s\n' "${LATENCIES[@]}" | sort -n > /tmp/latencies_sorted.txt
TOTAL_LAT=$(wc -l < /tmp/latencies_sorted.txt)
P50=$(sed -n "$((TOTAL_LAT * 50 / 100))p" /tmp/latencies_sorted.txt)
P95=$(sed -n "$((TOTAL_LAT * 95 / 100))p" /tmp/latencies_sorted.txt)
P99=$(sed -n "$((TOTAL_LAT * 99 / 100))p" /tmp/latencies_sorted.txt)
rm /tmp/latencies_sorted.txt 2>/dev/null

echo -e "  p50 latency:  ${GREEN}${P50}ms${NC}"
echo -e "  p95 latency:  ${YELLOW}${P95}ms${NC}"
echo -e "  p99 latency:  ${CYAN}${P99}ms${NC}"
echo ""
echo -e "${GREEN}Benchmark complete!${NC}"
echo ""
