# SwitchGate - Docker Quickstart Guide

> Get SwitchGate running in Docker in 5 minutes

---

## Prerequisites

- Docker 20.10+
- Docker Compose 2.0+
- 4GB RAM available

---

## Quick Start (3 Steps)

### Step 1: Configure Environment

```bash
# Copy environment template
cp .env.example .env

# Edit with your values
nano .env  # or vim, or any editor
```

**Minimum required values:**
```bash
DB_PASSWORD=your_secure_password
ENCRYPTION_KEY=your_32_character_encryption_key
```

### Step 2: Start Services

```bash
# Build and start everything
docker-compose up -d

# Wait for services to be ready (30-60 seconds)
docker-compose ps
```

### Step 3: Verify

```bash
# Check health
curl http://localhost:8080/actuator/health

# Test API
curl -X POST http://localhost:8080/api/v1/authorize \
  -H "Content-Type: application/json" \
  -H "X-Idempotency-Key: test-001" \
  -d '{
    "cardNumber": "4111111111111111",
    "amount": 1000.00,
    "currency": "NGN",
    "merchantId": "MERCHANT001",
    "merchantName": "Test Store"
  }'
```

---

## Common Commands

```bash
# View logs
docker-compose logs -f                    # All services
docker-compose logs -f switchgate        # Just SwitchGate

# Stop services
docker-compose down                       # Keep data
docker-compose down -v                    # Remove all data

# Rebuild after code changes
docker-compose up -d --build

# Access database
docker exec -it switchgate-postgres psql -U postgres -d switchgate

# Access Redis
docker exec -it switchgate-redis redis-cli
```

---

## Integration with Ledger/Settlement

### Option 1: Ledger/Settlement Already Dockerized

Connect them to SwitchGate's network:

```bash
# If running separately
docker network connect switchgate-network ledger-container
docker network connect switchgate-network settlement-container

# Update .env
LEDGER_BASE_URL=http://ledger-container:8081
SETTLEMENT_BASE_URL=http://settlement-container:8082
```

### Option 2: Ledger/Settlement on Host Machine

```bash
# Update .env to use host network
LEDGER_BASE_URL=http://host.docker.internal:8081
SETTLEMENT_BASE_URL=http://host.docker.internal:8082
```

---

## File Structure

```
SwitchGate/
├── docker-compose.yml           # Main orchestration
├── Dockerfile                   # Application build
├── .env                         # Your secrets (gitignored)
├── .env.example                 # Template
├── .dockerignore               # Build optimization
├── src/main/resources/
│   ├── application.properties           # Local dev config
│   └── application-docker.properties    # Docker config
└── DOCKERIZATION_GUIDE.md      # Full documentation
```

---

## Troubleshooting

### Port Conflicts

If port 8080 is taken:

```bash
# Edit .env
APP_PORT=8083  # Use different port

# Restart
docker-compose down
docker-compose up -d
```

### Database Connection Issues

```bash
# Check PostgreSQL is ready
docker-compose logs postgres | grep "ready to accept"

# Test connection
docker exec -it switchgate-postgres pg_isready -U postgres
```

### Service Won't Start

```bash
# Check logs for errors
docker-compose logs switchgate | tail -50

# Common issues:
# 1. Database not ready yet - wait 30 seconds
# 2. Ledger/Settlement not accessible - check URLs in .env
# 3. Encryption key not set - add ENCRYPTION_KEY to .env
```

---

## Production Considerations

**Before deploying to production:**

1. Change all default passwords
2. Set strong `ENCRYPTION_KEY` (256-bit)
3. Use Docker secrets or external vault
4. Enable HTTPS/TLS
5. Configure monitoring (Prometheus/Grafana)
6. Set up log aggregation
7. Use external PostgreSQL/Redis (not containerized)

---

## Support

- Full guide: `DOCKERIZATION_GUIDE.md`
- Architecture: `RESILIENCE4J_IMPLEMENTATION.md`
- Ledger/Settlement template: `DOCKERIZATION_GUIDE.md` (Section 2)

---

**Ready to go!** 🚀
