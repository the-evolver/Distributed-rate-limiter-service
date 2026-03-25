#!/bin/bash
# ============================================================
# Deployment Script — Live URL in Minutes
# ============================================================
# Supports: Railway (recommended), Render, Fly.io
#
# Usage:
#   ./deploy.sh            → Interactive (choose platform)
#   ./deploy.sh railway    → Deploy to Railway
#   ./deploy.sh render     → Deploy to Render
#   ./deploy.sh fly        → Deploy to Fly.io
# ============================================================

set -e

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
RED='\033[0;31m'
BOLD='\033[1m'
NC='\033[0m'

banner() {
    echo ""
    echo -e "${CYAN}╔══════════════════════════════════════════════════════╗${NC}"
    echo -e "${CYAN}║   Deploy — Distributed Rate Limiter                  ║${NC}"
    echo -e "${CYAN}╚══════════════════════════════════════════════════════╝${NC}"
    echo ""
}

# ═══════════════════════════════════════════════════════════════
# RAILWAY DEPLOYMENT (Recommended — best Java support + free tier)
# ═══════════════════════════════════════════════════════════════
deploy_railway() {
    echo -e "${BOLD}${CYAN}Deploying to Railway...${NC}"
    echo ""

    # Check CLI
    if ! command -v railway &> /dev/null; then
        echo -e "${YELLOW}Installing Railway CLI...${NC}"
        npm i -g @railway/cli 2>/dev/null || {
            echo -e "${RED}Failed to install. Install manually:${NC}"
            echo "  npm i -g @railway/cli"
            echo "  or: brew install railway"
            exit 1
        }
    fi
    echo -e "${GREEN}✓ Railway CLI installed${NC}"

    # Login
    if ! railway whoami &> /dev/null 2>&1; then
        echo -e "${YELLOW}Please log in to Railway:${NC}"
        railway login
    fi
    echo -e "${GREEN}✓ Authenticated${NC}"
    echo ""

    # Create project
    echo -e "${CYAN}Step 1: Creating Railway project...${NC}"
    echo -e "${YELLOW}When prompted, select 'Empty Project'${NC}"
    echo ""
    railway init

    echo ""
    echo -e "${CYAN}Step 2: Provisioning Redis...${NC}"
    railway add --plugin redis
    echo -e "${GREEN}✓ Redis provisioned${NC}"

    echo ""
    echo -e "${CYAN}Step 3: Provisioning MySQL...${NC}"
    railway add --plugin mysql
    echo -e "${GREEN}✓ MySQL provisioned${NC}"

    echo ""
    echo -e "${CYAN}Step 4: Setting environment variables...${NC}"
    railway variables set \
        SPRING_PROFILES_ACTIVE=docker \
        RATELIMITER_DEFAULT_ALGORITHM=TOKEN_BUCKET \
        RATELIMITER_DEFAULT_MAX_REQUESTS=100 \
        RATELIMITER_DEFAULT_WINDOW_SECONDS=60 2>/dev/null || true

    echo ""
    echo -e "${CYAN}Step 5: Deploying application...${NC}"
    echo -e "${YELLOW}(This takes 2-4 minutes for first build)${NC}"
    echo ""
    railway up

    echo ""
    echo -e "${CYAN}Step 6: Getting deployment URL...${NC}"
    railway domain

    RAILWAY_URL=$(railway domain 2>/dev/null | grep -o 'https://[^ ]*' | head -1)

    echo ""
    echo -e "${GREEN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
    echo -e "${GREEN}  ✓ DEPLOYED TO RAILWAY!${NC}"
    echo -e "${GREEN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
    echo ""
    echo -e "  Live URL:      ${BOLD}${CYAN}${RAILWAY_URL:-'Run: railway domain to generate'}${NC}"
    echo -e "  Status:        ${CYAN}\${RAILWAY_URL}/api/v1/status${NC}"
    echo -e "  Health:        ${CYAN}\${RAILWAY_URL}/api/v1/status/health${NC}"
    echo -e "  Demo:          ${CYAN}\${RAILWAY_URL}/api/v1/demo/public${NC}"
    echo -e "  Dashboard:     ${CYAN}https://railway.app/dashboard${NC}"
    echo ""
    echo -e "${YELLOW}  IMPORTANT: Run the DB schema on Railway MySQL:${NC}"
    echo -e "    railway connect mysql"
    echo -e "    mysql> source src/main/resources/db/schema.sql"
    echo ""
}

# ═══════════════════════════════════════════════════════════════
# RENDER DEPLOYMENT
# ═══════════════════════════════════════════════════════════════
deploy_render() {
    echo -e "${BOLD}${CYAN}Deploying to Render...${NC}"
    echo ""
    echo -e "${YELLOW}Render deploys via render.yaml Blueprint (already included).${NC}"
    echo ""
    echo -e "  ${BOLD}Steps:${NC}"
    echo ""
    echo -e "  1. Push code to GitHub first:"
    echo -e "     ${CYAN}./setup-github.sh${NC}"
    echo ""
    echo -e "  2. Go to ${CYAN}https://dashboard.render.com/blueprints${NC}"
    echo ""
    echo -e "  3. Click ${BOLD}'New Blueprint Instance'${NC}"
    echo ""
    echo -e "  4. Connect your GitHub repo:"
    echo -e "     ${CYAN}github.com/YOUR_USERNAME/distributed-rate-limiter${NC}"
    echo ""
    echo -e "  5. Render auto-detects ${BOLD}render.yaml${NC} and provisions:"
    echo -e "     • Web Service (Docker-based)"
    echo -e "     • Redis instance"
    echo -e "     • PostgreSQL database"
    echo ""
    echo -e "  6. Click ${BOLD}'Apply'${NC} — deployment takes 3-5 minutes"
    echo ""
    echo -e "  7. Your live URL will be:"
    echo -e "     ${CYAN}https://distributed-rate-limiter.onrender.com${NC}"
    echo ""
    echo -e "${YELLOW}  NOTE: Render free tier uses PostgreSQL, not MySQL.${NC}"
    echo -e "  The app handles this via Spring profiles. For production MySQL,"
    echo -e "  use Railway or add a PlanetScale/Aiven MySQL addon."
    echo ""
}

# ═══════════════════════════════════════════════════════════════
# FLY.IO DEPLOYMENT
# ═══════════════════════════════════════════════════════════════
deploy_fly() {
    echo -e "${BOLD}${CYAN}Deploying to Fly.io...${NC}"
    echo ""

    # Check CLI
    if ! command -v fly &> /dev/null; then
        echo -e "${YELLOW}Installing Fly CLI...${NC}"
        curl -L https://fly.io/install.sh | sh 2>/dev/null || {
            echo -e "${RED}Failed to install. Install manually:${NC}"
            echo "  curl -L https://fly.io/install.sh | sh"
            echo "  or: brew install flyctl"
            exit 1
        }
    fi
    echo -e "${GREEN}✓ Fly CLI installed${NC}"

    # Login
    if ! fly auth whoami &> /dev/null 2>&1; then
        echo -e "${YELLOW}Please log in to Fly.io:${NC}"
        fly auth login
    fi
    echo -e "${GREEN}✓ Authenticated${NC}"
    echo ""

    # Create Redis
    echo -e "${CYAN}Step 1: Creating Redis (Upstash)...${NC}"
    fly redis create --name rate-limiter-redis --region iad --plan free || true
    echo -e "${GREEN}✓ Redis created${NC}"

    # Create MySQL (via PlanetScale or Fly Postgres as alternative)
    echo ""
    echo -e "${CYAN}Step 2: Creating database...${NC}"
    echo -e "${YELLOW}Fly.io uses Postgres. Creating Fly Postgres cluster:${NC}"
    fly postgres create --name rate-limiter-db --region iad --initial-cluster-size 1 --vm-size shared-cpu-1x --volume-size 1 || true
    echo -e "${GREEN}✓ Database created${NC}"

    # Deploy
    echo ""
    echo -e "${CYAN}Step 3: Deploying application...${NC}"
    echo -e "${YELLOW}(First deploy takes 3-5 minutes)${NC}"
    fly deploy

    # Get URL
    echo ""
    FLY_URL="https://distributed-rate-limiter.fly.dev"

    echo -e "${GREEN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
    echo -e "${GREEN}  ✓ DEPLOYED TO FLY.IO!${NC}"
    echo -e "${GREEN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
    echo ""
    echo -e "  Live URL:   ${BOLD}${CYAN}$FLY_URL${NC}"
    echo -e "  Status:     ${CYAN}$FLY_URL/api/v1/status${NC}"
    echo -e "  Dashboard:  ${CYAN}https://fly.io/dashboard${NC}"
    echo ""
    echo -e "${YELLOW}  Set Redis URL:${NC}"
    echo -e "    fly secrets set SPRING_DATA_REDIS_HOST=<redis-host> SPRING_DATA_REDIS_PORT=<port>"
    echo ""
}

# ═══════════════════════════════════════════════════════════════
# INTERACTIVE SELECTOR
# ═══════════════════════════════════════════════════════════════
select_platform() {
    echo -e "${BOLD}Select deployment platform:${NC}"
    echo ""
    echo -e "  ${CYAN}1)${NC} Railway   ${GREEN}(recommended)${NC} — Best Java support, free Redis + MySQL"
    echo -e "  ${CYAN}2)${NC} Render    — Blueprint auto-deploy, free tier with PostgreSQL"
    echo -e "  ${CYAN}3)${NC} Fly.io    — Edge deployment, Upstash Redis, Fly Postgres"
    echo ""
    read -p "  Choose (1-3): " choice

    case $choice in
        1) deploy_railway ;;
        2) deploy_render ;;
        3) deploy_fly ;;
        *) echo -e "${RED}Invalid choice${NC}"; exit 1 ;;
    esac
}

# ─── Main ───
banner

case "${1:-}" in
    railway)  deploy_railway ;;
    render)   deploy_render ;;
    fly)      deploy_fly ;;
    "")       select_platform ;;
    *)
        echo "Usage: $0 [railway|render|fly]"
        exit 1
        ;;
esac
