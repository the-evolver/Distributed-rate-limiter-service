#!/bin/bash
# ============================================================
# GitHub Repository Setup & Push Script
# ============================================================
# This script:
# 1. Initializes Git repo
# 2. Creates GitHub repo via CLI (or guides manual setup)
# 3. Pushes all code
# 4. Verifies the push
#
# Prerequisites: git, gh (GitHub CLI) — optional but recommended
# ============================================================

set -e

GREEN='\033[0;32m'
YELLOW='\033[1;33m'
CYAN='\033[0;36m'
RED='\033[0;31m'
BOLD='\033[1m'
NC='\033[0m'

REPO_NAME="distributed-rate-limiter"

banner() {
    echo ""
    echo -e "${CYAN}╔══════════════════════════════════════════════════════╗${NC}"
    echo -e "${CYAN}║   GitHub Setup — Distributed Rate Limiter            ║${NC}"
    echo -e "${CYAN}╚══════════════════════════════════════════════════════╝${NC}"
    echo ""
}

step() {
    echo ""
    echo -e "${BOLD}${YELLOW}[$1/$TOTAL_STEPS] $2${NC}"
    echo -e "${YELLOW}$(printf '─%.0s' $(seq 1 50))${NC}"
}

TOTAL_STEPS=5

banner

# ─── Step 1: Check prerequisites ───
step 1 "Checking prerequisites"

if ! command -v git &> /dev/null; then
    echo -e "${RED}✗ git is not installed. Install it first:${NC}"
    echo "  macOS:   brew install git"
    echo "  Ubuntu:  sudo apt install git"
    exit 1
fi
echo -e "${GREEN}✓ git $(git --version | cut -d' ' -f3)${NC}"

HAS_GH=false
if command -v gh &> /dev/null; then
    HAS_GH=true
    echo -e "${GREEN}✓ GitHub CLI (gh) installed${NC}"
else
    echo -e "${YELLOW}⚠ GitHub CLI (gh) not found — will use manual setup${NC}"
    echo "  Install for auto-setup: brew install gh / apt install gh"
fi

# ─── Step 2: Initialize Git ───
step 2 "Initializing Git repository"

if [ -d ".git" ]; then
    echo -e "${YELLOW}Git repo already exists. Skipping init.${NC}"
else
    git init
    echo -e "${GREEN}✓ Git repository initialized${NC}"
fi

# Configure git if needed
if [ -z "$(git config user.email)" ]; then
    echo ""
    echo -e "${YELLOW}Git user not configured. Enter your details:${NC}"
    read -p "  Your name: " GIT_NAME
    read -p "  Your email: " GIT_EMAIL
    git config user.name "$GIT_NAME"
    git config user.email "$GIT_EMAIL"
    echo -e "${GREEN}✓ Git user configured${NC}"
fi

# ─── Step 3: Create GitHub repo ───
step 3 "Creating GitHub repository"

if [ "$HAS_GH" = true ]; then
    # Check if authenticated
    if ! gh auth status &> /dev/null; then
        echo -e "${YELLOW}Please authenticate with GitHub:${NC}"
        gh auth login
    fi

    # Check if repo already exists
    GH_USER=$(gh api user -q '.login' 2>/dev/null)
    if gh repo view "$GH_USER/$REPO_NAME" &> /dev/null; then
        echo -e "${YELLOW}Repository $GH_USER/$REPO_NAME already exists${NC}"
        REPO_URL="https://github.com/$GH_USER/$REPO_NAME"
    else
        echo -e "${CYAN}Creating public repository: $REPO_NAME${NC}"
        gh repo create "$REPO_NAME" \
            --public \
            --description "Production-grade distributed rate limiter — Java 17, Spring Boot 3, Redis Lua scripts, MySQL, Circuit Breaker" \
            --homepage "" \
            --source=. \
            --remote=origin

        REPO_URL="https://github.com/$GH_USER/$REPO_NAME"
        echo -e "${GREEN}✓ Repository created: $REPO_URL${NC}"
    fi
else
    echo ""
    echo -e "${YELLOW}Manual GitHub setup required:${NC}"
    echo ""
    echo "  1. Go to ${CYAN}https://github.com/new${NC}"
    echo "  2. Repository name: ${BOLD}$REPO_NAME${NC}"
    echo "  3. Description: Production-grade distributed rate limiter"
    echo "  4. Set to ${BOLD}Public${NC}"
    echo "  5. Do NOT initialize with README"
    echo "  6. Click 'Create repository'"
    echo ""
    read -p "  Enter your GitHub username: " GH_USER
    REPO_URL="https://github.com/$GH_USER/$REPO_NAME"
    echo ""
    echo -e "${CYAN}Setting remote...${NC}"

    # Remove old remote if exists
    git remote remove origin 2>/dev/null || true
    git remote add origin "https://github.com/$GH_USER/$REPO_NAME.git"
    echo -e "${GREEN}✓ Remote set to: $REPO_URL${NC}"
fi

# ─── Step 4: Commit and push ───
step 4 "Committing and pushing code"

# Ensure we're on main branch
git checkout -B main 2>/dev/null || git branch -M main

# Stage all files
git add -A

# Show what's being committed
echo ""
echo -e "${CYAN}Files to commit:${NC}"
git status --short | head -40
TOTAL_FILES=$(git status --short | wc -l)
echo -e "  ... ${BOLD}$TOTAL_FILES files total${NC}"
echo ""

# Commit
git commit -m "feat: initial commit — distributed rate limiter service

Production-grade distributed rate limiting service:
- Token Bucket + Sliding Window Log algorithms (strategy pattern)
- Redis Lua scripts for atomic check-and-decrement (zero race conditions)
- Spring AOP @RateLimit annotation for declarative rate limiting
- Resilience4j circuit breaker with in-memory fallback
- MySQL rule persistence with TTL-cached reads
- REST API for rule management
- Docker Compose + K8s manifests
- CI/CD via GitHub Actions

Tech: Java 17, Spring Boot 3, Redis 7, MySQL 8, Resilience4j, Caffeine"

echo -e "${GREEN}✓ Committed${NC}"

# Push
echo ""
echo -e "${CYAN}Pushing to GitHub...${NC}"
git push -u origin main

echo -e "${GREEN}✓ Code pushed successfully!${NC}"

# ─── Step 5: Post-push setup ───
step 5 "Post-push configuration"

if [ "$HAS_GH" = true ]; then
    # Add topics/tags
    gh repo edit "$GH_USER/$REPO_NAME" \
        --add-topic "rate-limiter" \
        --add-topic "java" \
        --add-topic "spring-boot" \
        --add-topic "redis" \
        --add-topic "distributed-systems" \
        --add-topic "token-bucket" \
        --add-topic "sliding-window" \
        --add-topic "circuit-breaker" \
        --add-topic "spring-aop" 2>/dev/null || true

    echo -e "${GREEN}✓ Repository topics added${NC}"
fi

# ─── Summary ───
echo ""
echo -e "${GREEN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
echo -e "${GREEN}  ✓ GitHub push complete!${NC}"
echo -e "${GREEN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${NC}"
echo ""
echo -e "  Repository:   ${CYAN}$REPO_URL${NC}"
echo -e "  Actions CI:   ${CYAN}$REPO_URL/actions${NC}"
echo -e "  Docker Image: ${CYAN}ghcr.io/${GH_USER,,}/$REPO_NAME${NC}"
echo ""
echo -e "${YELLOW}  Next step → Deploy to get a live URL:${NC}"
echo -e "    ${CYAN}./deploy.sh${NC}"
echo ""
