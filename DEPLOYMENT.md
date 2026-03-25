# Deployment Guide

This guide covers deploying the Distributed Rate Limiter to production with a **live public URL**.

---

## Quick Deploy (Recommended Path)

```bash
# 1. Push to GitHub
chmod +x setup-github.sh deploy.sh
./setup-github.sh

# 2. Deploy (interactive — choose platform)
./deploy.sh
```

---

## Option A: Railway (Recommended)

Railway is the best choice for this stack — native support for Java Docker builds, one-click Redis and MySQL provisioning, and a generous free tier.

### Prerequisites
- GitHub account
- Railway account (sign up at [railway.app](https://railway.app) with GitHub)
- Railway CLI: `npm i -g @railway/cli`

### Steps

**Step 1: Login and create project**
```bash
railway login
railway init
# Select "Empty Project"
```

**Step 2: Add Redis**
```bash
railway add --plugin redis
```

**Step 3: Add MySQL**
```bash
railway add --plugin mysql
```

**Step 4: Connect MySQL and run schema**
```bash
railway connect mysql
# In the MySQL shell:
source src/main/resources/db/schema.sql
exit
```

**Step 5: Set environment variables**
```bash
railway variables set SPRING_PROFILES_ACTIVE=docker
```
Railway auto-injects `MYSQL_URL`, `REDIS_URL`, etc. from provisioned services.

You may need to map these to Spring's expected variables in Railway's dashboard:
- `SPRING_DATASOURCE_URL` → use the `MYSQL_URL` value but formatted as JDBC: `jdbc:mysql://HOST:PORT/railway?useSSL=false&allowPublicKeyRetrieval=true`
- `SPRING_DATASOURCE_USERNAME` → from `MYSQLUSER`
- `SPRING_DATASOURCE_PASSWORD` → from `MYSQLPASSWORD`
- `SPRING_DATA_REDIS_HOST` → from `REDISHOST`
- `SPRING_DATA_REDIS_PORT` → from `REDISPORT`
- `SPRING_DATA_REDIS_PASSWORD` → from `REDISPASSWORD` (if set)

**Step 6: Deploy**
```bash
railway up
```

**Step 7: Generate public URL**
```bash
railway domain
```

Your app is now live at `https://distributed-rate-limiter-production.up.railway.app` (or similar).

**Step 8: Verify**
```bash
curl https://YOUR_URL/api/v1/status/health
curl https://YOUR_URL/api/v1/demo/public
```

### CI/CD with Railway
Add `RAILWAY_TOKEN` to your GitHub repo secrets:
1. Generate token: `railway tokens create`
2. GitHub → Settings → Secrets → New secret → `RAILWAY_TOKEN`
3. The GitHub Actions pipeline (`.github/workflows/ci-cd.yml`) auto-deploys on push to `main`

---

## Option B: Render

Render supports Blueprint-based deployment that auto-provisions all services from `render.yaml`.

### Prerequisites
- GitHub account
- Render account (sign up at [render.com](https://render.com))

### Steps

1. Push code to GitHub: `./setup-github.sh`
2. Go to [render.com/blueprints](https://dashboard.render.com/blueprints)
3. Click **"New Blueprint Instance"**
4. Connect your `distributed-rate-limiter` repo
5. Render detects `render.yaml` and shows all services to provision
6. Click **"Apply"**

Render provisions: Web Service + Redis + PostgreSQL (free tier uses Postgres instead of MySQL).

**Important:** Render free tier spins down after 15 min of inactivity. First request after spindown takes ~30s.

### Adapting for PostgreSQL
The project includes `application-postgres.yml`. Set this env var in Render:
```
SPRING_PROFILES_ACTIVE=postgres
```
JPA's `ddl-auto: update` will create tables automatically on first boot.

---

## Option C: Fly.io

Fly.io provides edge deployment with global distribution.

### Prerequisites
- Fly.io account
- Fly CLI: `curl -L https://fly.io/install.sh | sh`

### Steps

**Step 1: Login**
```bash
fly auth login
```

**Step 2: Launch app (uses existing `fly.toml`)**
```bash
fly launch --copy-config --yes
```

**Step 3: Create Upstash Redis**
```bash
fly redis create --name rate-limiter-redis --region iad --plan free
# Note the REDIS_URL output
```

**Step 4: Create Postgres**
```bash
fly postgres create --name rate-limiter-db --region iad \
  --initial-cluster-size 1 --vm-size shared-cpu-1x --volume-size 1
fly postgres attach rate-limiter-db
```

**Step 5: Set secrets**
```bash
fly secrets set \
  SPRING_PROFILES_ACTIVE=postgres \
  SPRING_DATA_REDIS_HOST=<redis-host> \
  SPRING_DATA_REDIS_PORT=<redis-port> \
  SPRING_DATA_REDIS_PASSWORD=<redis-password>
```

**Step 6: Deploy**
```bash
fly deploy
```

Live at: `https://distributed-rate-limiter.fly.dev`

---

## Option D: Docker on Any VPS

For AWS EC2, DigitalOcean Droplets, Hetzner, etc.

### Steps

```bash
# SSH into your server
ssh user@your-server

# Install Docker
curl -fsSL https://get.docker.com | sh

# Clone repo
git clone https://github.com/YOUR_USERNAME/distributed-rate-limiter.git
cd distributed-rate-limiter

# Start everything
docker compose up -d

# Verify
curl http://localhost:8080/api/v1/status/health
```

### Add HTTPS with Caddy (reverse proxy)
```bash
# Install Caddy
apt install caddy

# Configure
echo 'yourdomain.com {
    reverse_proxy localhost:8080
}' > /etc/caddy/Caddyfile

# Restart (auto-provisions Let's Encrypt SSL)
systemctl restart caddy
```

Now live at `https://yourdomain.com/api/v1/status`

---

## Post-Deployment Checklist

After deploying to any platform:

- [ ] Health check returns 200: `GET /api/v1/status/health`
- [ ] Redis connected: check `redisAvailable: true` in status
- [ ] DB schema loaded: `GET /api/v1/rules` returns seed rules
- [ ] Rate limiting works: hit `/api/v1/demo/public` 11+ times rapidly
- [ ] Headers present: check `X-RateLimit-Remaining` in response
- [ ] 429 returned when limit exceeded

### Update README with live URL

After deployment, update your GitHub README with the live URL badge:

```markdown
[![Live Demo](https://img.shields.io/badge/Live_Demo-Online-brightgreen)](https://YOUR_URL/api/v1/status)
```

---

## Environment Variables Reference

| Variable | Required | Default | Description |
|----------|----------|---------|-------------|
| `SPRING_PROFILES_ACTIVE` | Yes | - | `docker` (MySQL) or `postgres` |
| `SPRING_DATASOURCE_URL` | Yes | - | JDBC connection string |
| `SPRING_DATASOURCE_USERNAME` | Yes | - | DB username |
| `SPRING_DATASOURCE_PASSWORD` | Yes | - | DB password |
| `SPRING_DATA_REDIS_HOST` | Yes | localhost | Redis hostname |
| `SPRING_DATA_REDIS_PORT` | No | 6379 | Redis port |
| `SPRING_DATA_REDIS_PASSWORD` | No | - | Redis password (if auth enabled) |
| `RATELIMITER_DEFAULT_ALGORITHM` | No | TOKEN_BUCKET | Default algorithm |
| `RATELIMITER_DEFAULT_MAX_REQUESTS` | No | 100 | Default max requests |
| `RATELIMITER_DEFAULT_WINDOW_SECONDS` | No | 60 | Default window |
