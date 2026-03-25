# Distributed Rate Limiter Service

[![Java 17](https://img.shields.io/badge/Java-17-orange.svg)](https://openjdk.org/projects/jdk/17/)
[![Spring Boot 3](https://img.shields.io/badge/Spring%20Boot-3.2-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Redis](https://img.shields.io/badge/Redis-7.2-red.svg)](https://redis.io/)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![CI/CD](https://github.com/the-evolver/distributed-rate-limiter/actions/workflows/ci-cd.yml/badge.svg)](https://github.com/the-evolver/distributed-rate-limiter/actions)

> Production-grade distributed rate limiting service built with Java 17, Spring Boot 3, Redis (Lua scripts), and MySQL. Supports **Token Bucket** and **Sliding Window Log** algorithms with a config-switchable strategy pattern, circuit breaker for Redis failure fallback, and a Spring AOP `@RateLimit` annotation for declarative rate limiting.

---

## Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                    Spring Boot Application                   │
│                                                              │
│  ┌──────────────┐    ┌──────────────────────────────────┐   │
│  │  @RateLimit   │───▶│         AOP Aspect               │   │
│  │  Annotation   │    │  (intercepts annotated methods)   │   │
│  └──────────────┘    └──────────┬───────────────────────┘   │
│                                  │                           │
│                    ┌─────────────▼─────────────┐            │
│                    │    Key Resolver            │            │
│                    │  (IP / User / API Key)     │            │
│                    └─────────────┬─────────────┘            │
│                                  │                           │
│                    ┌─────────────▼─────────────┐            │
│                    │  RateLimiterService        │            │
│                    │  (orchestrator)            │            │
│                    └──┬───────────────────┬────┘            │
│                       │                   │                  │
│           ┌───────────▼──┐    ┌──────────▼──────────┐      │
│           │ Rule Resolver │    │  Circuit Breaker     │      │
│           │ (MySQL cache) │    │  (Resilience4j)      │      │
│           └───────────┬──┘    └──────────┬──────────┘      │
│                       │                   │                  │
│            ┌──────────▼──────────────────▼───────┐          │
│            │     Strategy Pattern (Algorithm)     │          │
│            ├──────────────────┬───────────────────┤          │
│            │   Token Bucket   │  Sliding Window    │          │
│            │   (Lua Script)   │  (Lua Script)      │          │
│            └────────┬─────────┴────────┬──────────┘          │
│                     │                  │                      │
│         ┌───────────▼──────────────────▼──────────┐         │
│         │              Redis                       │         │
│         │  (Atomic Lua scripts for consistency)    │         │
│         └──────────────────────────────────────────┘         │
│                                                              │
│         ┌──────────────────────────────────────────┐         │
│         │       In-Memory Fallback (Caffeine)      │         │
│         │  (activated when circuit breaker opens)   │         │
│         └──────────────────────────────────────────┘         │
└─────────────────────────────────────────────────────────────┘
```

## Features

| Feature | Details |
|---------|---------|
| **Dual Algorithms** | Token Bucket (burst-friendly) + Sliding Window Log (precise) — switchable via config or per-endpoint |
| **Atomic Redis Ops** | Lua scripts for check-and-decrement — zero race conditions under concurrent load |
| **Spring AOP Annotation** | `@RateLimit(key, limit, window)` — one line to rate-limit any method |
| **Circuit Breaker** | Resilience4j circuit breaker on Redis — automatic failover to in-memory limiting |
| **In-Memory Fallback** | Caffeine-based per-instance fallback with auto-cleanup when Redis recovers |
| **Rule Persistence** | MySQL-backed rules with TTL-cached reads — hot-reload without restart |
| **Flexible Key Resolution** | Per-IP, per-user, per-API-key, or combined — configurable per endpoint |
| **Standard Headers** | `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `Retry-After` on every response |
| **Full REST API** | CRUD operations on rules, health checks, cache management |

---

## Quick Start

### Prerequisites
- Docker & Docker Compose
- Java 17+ (for local dev)
- Maven 3.8+ (for local dev)

### Option 1: Docker Compose (recommended)

```bash
# Clone and start everything
git clone https://github.com/the-evolver/distributed-rate-limiter.git
cd distributed-rate-limiter

# Start Redis + MySQL + Application
docker-compose up -d

# Verify
curl http://localhost:8080/api/v1/status | jq
```

### Option 2: Local Development

```bash
# 1. Start Redis and MySQL only
docker-compose up -d redis mysql

# 2. Wait for MySQL to be ready (10-15 seconds)
sleep 15

# 3. Run the application
./mvnw spring-boot:run

# 4. Run tests
chmod +x test-local.sh
./test-local.sh
```

---

## API Reference

### Demo Endpoints (with `@RateLimit`)

| Method | Endpoint | Algorithm | Limit | Key Type |
|--------|----------|-----------|-------|----------|
| `GET` | `/api/v1/demo/public` | Token Bucket | 10/min | Per IP |
| `POST` | `/api/v1/demo/login` | Sliding Window | 5/5min | Per IP |
| `GET` | `/api/v1/demo/premium` | Token Bucket | 100/min | Per API Key |
| `GET` | `/api/v1/demo/user-data` | Sliding Window | 20/min | Per User+Endpoint |
| `GET` | `/api/v1/demo/db-rule` | From DB | From DB | Per IP |
| `GET` | `/api/v1/demo/programmatic` | Default | Default | Query param |

### Rule Management

```bash
# List all rules
curl http://localhost:8080/api/v1/rules | jq

# Create a rule
curl -X POST http://localhost:8080/api/v1/rules \
  -H "Content-Type: application/json" \
  -d '{
    "ruleKey": "my-api",
    "ruleType": "KEY_BASED",
    "algorithm": "TOKEN_BUCKET",
    "maxRequests": 200,
    "windowSeconds": 60,
    "burstCapacity": 300,
    "refillRate": 3.33,
    "description": "Custom API rate limit"
  }'

# Toggle rule on/off
curl -X PATCH "http://localhost:8080/api/v1/rules/1/toggle?enabled=false"
```

### System Status

```bash
# Full status (Redis, circuit breaker, active rules)
curl http://localhost:8080/api/v1/status | jq

# Health check
curl http://localhost:8080/api/v1/status/health | jq

# Refresh rule cache
curl -X POST http://localhost:8080/api/v1/status/cache/refresh

# Spring Actuator
curl http://localhost:8080/api/actuator/health | jq
```

### Response Headers

Every rate-limited response includes:
```
X-RateLimit-Limit: 10
X-RateLimit-Remaining: 7
X-RateLimit-Algorithm: TOKEN_BUCKET
Retry-After: 45          (only on 429)
```

---

## Using the `@RateLimit` Annotation

```java
// Simple: 100 requests per minute per IP
@RateLimit(key = "my-endpoint", limit = 100, windowSeconds = 60, keyType = KeyType.IP)
public ResponseEntity<?> myEndpoint() { ... }

// Login protection: 5 attempts per 5 minutes, sliding window
@RateLimit(
    key = "login",
    limit = 5,
    windowSeconds = 300,
    algorithm = Algorithm.SLIDING_WINDOW,
    keyType = KeyType.IP,
    message = "Too many login attempts"
)
public ResponseEntity<?> login() { ... }

// Premium API: high limit with burst support
@RateLimit(
    key = "premium",
    limit = 1000,
    windowSeconds = 60,
    algorithm = Algorithm.TOKEN_BUCKET,
    keyType = KeyType.API_KEY,
    burstCapacity = 1500
)
public ResponseEntity<?> premiumData() { ... }
```

---

## Tech Stack

- **Java 17** — Records, sealed classes, pattern matching
- **Spring Boot 3.2** — Web, AOP, Data JPA, Data Redis, Actuator
- **Redis 7** — Primary rate limit data store with Lua scripts
- **MySQL 8** — Rule persistence and audit logging
- **Resilience4j** — Circuit breaker for Redis failure handling
- **Caffeine** — High-performance in-memory cache for fallback
- **Docker + Docker Compose** — Local development and deployment
- **Lombok** — Reduced boilerplate

---

## Deploy to Production

Get a live URL in under 5 minutes. See [DEPLOYMENT.md](DEPLOYMENT.md) for full guide.

```bash
# 1. Push to GitHub
./setup-github.sh

# 2. Deploy (choose Railway, Render, or Fly.io)
./deploy.sh
```

| Platform | Command | Free Tier | Native MySQL | 
|----------|---------|-----------|-------------|
| **Railway** | `./deploy.sh railway` | ✅ 500 hrs/mo | ✅ | 
| **Render** | `./deploy.sh render` | ✅ (spins down) | ❌ (Postgres) |
| **Fly.io** | `./deploy.sh fly` | ✅ 3 VMs | ❌ (Postgres) |
| **Any VPS** | `docker compose up -d` | Depends | ✅ |

---

## Project Structure

```
distributed-rate-limiter/
├── src/main/java/com/ratelimiter/
│   ├── algorithm/          ← Token Bucket + Sliding Window + In-Memory Fallback
│   ├── annotation/         ← @RateLimit custom annotation
│   ├── aop/                ← Spring AOP aspect (enforces annotation)
│   ├── config/             ← Redis config + Strategy Pattern wiring
│   ├── controller/         ← REST API (demo, rules, status)
│   ├── dto/                ← Request/Response DTOs
│   ├── entity/             ← JPA entity (RateLimitRule)
│   ├── exception/          ← Global error handler + 429 responses
│   ├── repository/         ← Spring Data JPA repository
│   ├── resolver/           ← Key resolver (IP, User, API Key)
│   └── service/            ← Core orchestrator + Rule management
├── src/main/resources/
│   ├── scripts/            ← Redis Lua scripts (atomic ops)
│   ├── db/schema.sql       ← MySQL schema + seed data
│   └── application.yml     ← Full configuration
├── .github/workflows/      ← CI/CD pipeline
├── k8s/                    ← Kubernetes manifests
├── docker-compose.yml      ← Local development stack
├── Dockerfile              ← Multi-stage production build
├── railway.toml            ← Railway deploy config
├── render.yaml             ← Render Blueprint
├── fly.toml                ← Fly.io config
└── api-tests.http          ← API test collection
```

---

## License

MIT
