#!/bin/bash
# ============================================================
# Distributed Rate Limiter - Startup Script
# ============================================================
# This script starts the complete stack locally.
#
# Usage:
#   ./start.sh          → Docker Compose (full stack)
#   ./start.sh local    → Redis+MySQL in Docker, app via Maven
#   ./start.sh stop     → Stop everything
# ============================================================

set -e

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
RED='\033[0;31m'
NC='\033[0m'

banner() {
    echo ""
    echo -e "${CYAN}╔══════════════════════════════════════════════════╗${NC}"
    echo -e "${CYAN}║     Distributed Rate Limiter Service             ║${NC}"
    echo -e "${CYAN}║     Java 17 • Spring Boot 3 • Redis • MySQL      ║${NC}"
    echo -e "${CYAN}╚══════════════════════════════════════════════════╝${NC}"
    echo ""
}

check_prereqs() {
    echo -e "${YELLOW}Checking prerequisites...${NC}"

    if ! command -v docker &> /dev/null; then
        echo -e "${RED}✗ Docker is not installed. Please install Docker first.${NC}"
        exit 1
    fi
    echo -e "${GREEN}✓ Docker${NC}"

    if ! command -v docker compose &> /dev/null && ! command -v docker-compose &> /dev/null; then
        echo -e "${RED}✗ Docker Compose is not installed.${NC}"
        exit 1
    fi
    echo -e "${GREEN}✓ Docker Compose${NC}"

    if [ "$1" == "local" ]; then
        if ! command -v java &> /dev/null; then
            echo -e "${RED}✗ Java is not installed. Please install Java 17+.${NC}"
            exit 1
        fi
        java_version=$(java -version 2>&1 | head -1 | cut -d'"' -f2 | cut -d'.' -f1)
        echo -e "${GREEN}✓ Java $java_version${NC}"

        if ! command -v mvn &> /dev/null && [ ! -f "./mvnw" ]; then
            echo -e "${RED}✗ Maven not found. Install Maven 3.8+ or use Docker mode.${NC}"
            exit 1
        fi
        echo -e "${GREEN}✓ Maven${NC}"
    fi
    echo ""
}

start_docker_full() {
    banner
    check_prereqs "docker"

    echo -e "${YELLOW}Starting full stack with Docker Compose...${NC}"
    docker compose up -d --build

    echo ""
    echo -e "${YELLOW}Waiting for services to be healthy...${NC}"
    sleep 5

    # Wait for app to be ready (max 60 seconds)
    for i in $(seq 1 30); do
        if curl -s http://localhost:8080/api/v1/status/health > /dev/null 2>&1; then
            echo ""
            echo -e "${GREEN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
            echo -e "${GREEN}  ✓ All services are UP and HEALTHY!${NC}"
            echo -e "${GREEN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
            echo ""
            echo -e "  API Base URL:  ${CYAN}http://localhost:8080/api${NC}"
            echo -e "  Status:        ${CYAN}http://localhost:8080/api/v1/status${NC}"
            echo -e "  Health:        ${CYAN}http://localhost:8080/api/v1/status/health${NC}"
            echo -e "  Demo:          ${CYAN}http://localhost:8080/api/v1/demo/public${NC}"
            echo -e "  Rules:         ${CYAN}http://localhost:8080/api/v1/rules${NC}"
            echo -e "  Actuator:      ${CYAN}http://localhost:8080/api/actuator/health${NC}"
            echo ""
            echo -e "  Run tests:     ${YELLOW}./test-local.sh${NC}"
            echo -e "  View logs:     ${YELLOW}docker compose logs -f app${NC}"
            echo -e "  Stop:          ${YELLOW}./start.sh stop${NC}"
            echo ""
            return 0
        fi
        echo -n "."
        sleep 2
    done

    echo ""
    echo -e "${RED}✗ Application did not start within 60 seconds.${NC}"
    echo -e "  Check logs: docker compose logs app"
    return 1
}

start_local_dev() {
    banner
    check_prereqs "local"

    echo -e "${YELLOW}Starting Redis + MySQL via Docker...${NC}"
    docker compose up -d redis mysql

    echo -e "${YELLOW}Waiting for databases to be ready...${NC}"
    sleep 15

    # Verify Redis
    if docker exec ratelimiter-redis redis-cli ping 2>/dev/null | grep -q PONG; then
        echo -e "${GREEN}✓ Redis is ready${NC}"
    else
        echo -e "${RED}✗ Redis failed to start${NC}"
        exit 1
    fi

    # Verify MySQL
    if docker exec ratelimiter-mysql mysqladmin ping -u root -prootpass 2>/dev/null | grep -q alive; then
        echo -e "${GREEN}✓ MySQL is ready${NC}"
    else
        echo -e "${RED}✗ MySQL failed to start${NC}"
        exit 1
    fi

    echo ""
    echo -e "${YELLOW}Starting Spring Boot application...${NC}"
    echo -e "${CYAN}(Press Ctrl+C to stop)${NC}"
    echo ""

    if [ -f "./mvnw" ]; then
        ./mvnw spring-boot:run
    else
        mvn spring-boot:run
    fi
}

stop_all() {
    echo -e "${YELLOW}Stopping all services...${NC}"
    docker compose down
    echo -e "${GREEN}✓ All services stopped.${NC}"
}

# ─── Main ───
case "${1:-docker}" in
    local)
        start_local_dev
        ;;
    stop)
        stop_all
        ;;
    docker|"")
        start_docker_full
        ;;
    *)
        echo "Usage: $0 [docker|local|stop]"
        echo "  docker  - Start everything in Docker (default)"
        echo "  local   - Start Redis+MySQL in Docker, app via Maven"
        echo "  stop    - Stop all services"
        exit 1
        ;;
esac
