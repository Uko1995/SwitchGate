# SwitchGate Dockerization - Implementation Guide

> **For:** Ledger & Settlement Service Teams  
> **Purpose:** Standardized Docker deployment approach  
> **Version:** 1.0.0  
> **Date:** June 2025

---

## Table of Contents

1. [Overview](#overview)
2. [Architecture](#architecture)
3. [Prerequisites](#prerequisites)
4. [Implementation Steps](#implementation-steps)
5. [Configuration Standards](#configuration-standards)
6. [Service Integration](#service-integration)
7. [Testing & Verification](#testing--verification)
8. [Troubleshooting](#troubleshooting)

---

## Overview

This guide provides a **standardized approach** for dockerizing microservices that integrate with SwitchGate. Following this guide ensures:

- ✅ Consistent deployment across all services
- ✅ Seamless service-to-service communication
- ✅ Shared networking and discovery
- ✅ Standardized monitoring and health checks
- ✅ Environment-based configuration

### Services Covered

- **SwitchGate** (Payment Gateway) - Port 8080
- **Ledger Service** (Fund Management) - Port 8081
- **Settlement Service** (Transaction Settlement) - Port 8082

---

## Architecture

### Network Topology

```
┌─────────────────────────────────────────────────────────────────────────────┐
│                    Docker Network: switchgate-network                        │
│                           (Bridge Driver)                                    │
│                                                                              │
│  ┌─────────────────────────────────────────────────────────────────────┐   │
│  │                         SwitchGate (Port 8080)                       │   │
│  │  ┌──────────────┐  ┌──────────────┐  ┌──────────────────────────┐   │   │
│  │  │  PostgreSQL  │  │    Redis     │  │       RabbitMQ           │   │   │
│  │  │   Port 5432  │  │   Port 6379  │  │     Port 5672/15672      │   │   │
│  │  └──────────────┘  └──────────────┘  └──────────────────────────┘   │   │
│  └─────────────────────────────────────────────────────────────────────┘   │
│                                     │                                        │
│                                     │ HTTP Calls                             │
│                                     ▼                                        │
│  ┌─────────────────────────┐        ┌─────────────────────────┐             │
│  │   Ledger Service        │◄──────►│   Settlement Service    │             │
│  │      Port 8081          │        │      Port 8082          │             │
│  └─────────────────────────┘        └─────────────────────────┘             │
│                                                                              │
│  Connection Strings:                                                         │
│  - SwitchGate → Ledger: http://ledger:8081                                  │
│  - SwitchGate → Settlement: http://settlement:8082                          │
└─────────────────────────────────────────────────────────────────────────────┘
```

---

## Prerequisites

### Required Software

```bash
# Install Docker
curl -fsSL https://get.docker.com -o get-docker.sh
sh get-docker.sh

# Install Docker Compose
sudo curl -L "https://github.com/docker/compose/releases/latest/download/docker-compose-$(uname -s)-$(uname -m)" -o /usr/local/bin/docker-compose
sudo chmod +x /usr/local/bin/docker-compose

# Verify installation
docker --version
docker-compose --version
```

### Required Knowledge

- Basic Docker concepts (images, containers, networks)
- Spring Boot profiles
- Environment variable configuration

---

## Implementation Steps

### Step 1: Project Structure

Your project should have this structure:

```
ledger-service/                    # or settlement-service/
├── src/
│   └── main/
│       ├── java/
│       └── resources/
│           ├── application.properties
│           └── application-docker.properties  ← NEW
├── Dockerfile                     ← NEW
├── docker-compose.yml             ← NEW (optional, for local deps)
├── .dockerignore                  ← NEW
├── .env.example                   ← NEW
└── pom.xml / build.gradle
```

### Step 2: Create Dockerfile

Create a file named `Dockerfile` in your project root:

```dockerfile
# =============================================================================
# [SERVICE NAME] - Dockerfile
# Template for Spring Boot Microservices
# =============================================================================

# Stage 1: Build the application
FROM eclipse-temurin:17-jdk-alpine AS builder

# Install Maven (if using Maven)
RUN apk add --no-cache maven

WORKDIR /app

# Copy dependency file first (for layer caching)
COPY pom.xml .
RUN mvn dependency:go-offline -B

# Copy source code
COPY src ./src

# Build application
RUN mvn clean package -DskipTests -B

# Stage 2: Runtime image
FROM eclipse-temurin:17-jre-alpine

LABEL maintainer="Your Team"
LABEL description="[Service Name] Microservice"
LABEL version="1.0.0"

# Create non-root user
RUN addgroup -S appgroup && adduser -S appuser -G appgroup

WORKDIR /app

# Copy JAR from builder
COPY --from=builder /app/target/*.jar app.jar
RUN chown -R appuser:appgroup /app

USER appuser

# Expose service port
EXPOSE 8081  # Change to 8082 for Settlement

# Health check
HEALTHCHECK --interval=30s --timeout=3s --start-period=60s --retries=3 \
    CMD wget --no-verbose --tries=1 --spider http://localhost:8081/actuator/health || exit 1

# JVM options
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"
ENV SPRING_PROFILES_ACTIVE=docker

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
```

### Step 3: Create application-docker.properties

Create `src/main/resources/application-docker.properties`:

```properties
# =============================================================================
# Docker Profile Configuration
# =============================================================================

spring.application.name=[SERVICE_NAME]
server.port=${SERVER_PORT:8081}  # 8081 for Ledger, 8082 for Settlement

# =============================================================================
# Database Configuration
# =============================================================================
spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5432/[DB_NAME]}
spring.datasource.username=${DB_USERNAME:}
spring.datasource.password=${DB_PASSWORD:}
spring.datasource.driver-class-name=org.postgresql.Driver

# Connection Pool
spring.datasource.hikari.maximum-pool-size=10
spring.datasource.hikari.minimum-idle=5

# =============================================================================
# JPA / Hibernate
# =============================================================================
spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect
spring.jpa.hibernate.ddl-auto=validate
spring.jpa.show-sql=false

# =============================================================================
# Flyway Migration
# =============================================================================
spring.flyway.enabled=true
spring.flyway.locations=classpath:db/migration
spring.flyway.baseline-on-migrate=true

# =============================================================================
# Actuator & Health Checks
# =============================================================================
management.endpoints.web.exposure.include=health,info,metrics
management.endpoint.health.show-details=always
management.health.db.enabled=true

# =============================================================================
# Logging
# =============================================================================
logging.level.com.yourcompany=${LOGGING_LEVEL:INFO}
logging.pattern.console=%d{yyyy-MM-dd HH:mm:ss} - %msg%n
```

### Step 4: Create .dockerignore

Create `.dockerignore`:

```
.git
.gitignore
*.md
.idea/
.vscode/
target/
build/
*.jar
*.log
.mvn/
mvnw*
Dockerfile
docker-compose*.yml
.dockerignore
.env
.env.*
.DS_Store
```

### Step 5: Create .env.example

Create `.env.example` (template for environment variables):

```bash
# =============================================================================
# [SERVICE_NAME] - Environment Configuration
# =============================================================================

# Database
DB_NAME=[SERVICE_DB_NAME]
DB_USERNAME=postgres
DB_PASSWORD=changeme
DB_URL=jdbc:postgresql://postgres:5432/[SERVICE_DB_NAME]

# Service Port
SERVER_PORT=8081  # 8081 for Ledger, 8082 for Settlement

# Logging
LOGGING_LEVEL=INFO

# Security (if applicable)
JWT_SECRET=your-secret
```

### Step 6: Update application.properties

Modify your main `application.properties` to use environment variables:

```properties
# BEFORE (hardcoded):
server.port=8081
spring.datasource.url=jdbc:postgresql://localhost:5432/ledgerdb

# AFTER (environment variables with defaults):
server.port=${SERVER_PORT:8081}
spring.datasource.url=${DB_URL:jdbc:postgresql://localhost:5432/ledgerdb}
spring.datasource.username=${DB_USERNAME:}
spring.datasource.password=${DB_PASSWORD:}
```

---

## Configuration Standards

### Port Allocation

| Service | Port | Purpose |
|---------|------|---------|
| SwitchGate | 8080 | Payment Gateway API |
| Ledger | 8081 | Fund reservation/release |
| Settlement | 8082 | Transaction settlement |
| PostgreSQL | 5432 | Database (each service has own DB) |
| Redis | 6379 | Cache (shared) |
| RabbitMQ | 5672 | Message broker (shared) |

### Service Naming Convention

In Docker Compose, use these exact service names:

- **switchgate** (main application)
- **ledger** (fund management)
- **settlement** (transaction settlement)
- **postgres** (if service-specific)
- **redis** (shared cache)
- **rabbitmq** (shared message broker)

### Network Configuration

All services **MUST** connect to the same Docker network:

```yaml
# In your docker-compose.yml
networks:
  default:
    external:
      name: switchgate-network
```

Or connect existing containers:

```bash
# If your service is already running
docker network connect switchgate-network <your-container-name>
```

---

## Service Integration

### For Ledger Service

#### API Contract

SwitchGate expects these endpoints:

```
POST /reserve
POST /release
```

#### Response Format

Include the `reason` field for failures:

```json
{
  "success": false,
  "reason": "INSUFFICIENT_FUNDS",
  "message": "Account has insufficient funds",
  "data": {
    "status": "REJECTED",
    "reason": "INSUFFICIENT_FUNDS"
  }
}
```

#### Docker Run Command

```bash
# Build image
docker build -t ledger-service:latest .

# Run container
docker run -d \
  --name ledger \
  --network switchgate-network \
  -p 8081:8081 \
  -e SPRING_PROFILES_ACTIVE=docker \
  -e DB_URL=jdbc:postgresql://switchgate-postgres:5432/ledgerdb \
  -e DB_USERNAME=postgres \
  -e DB_PASSWORD=secret \
  ledger-service:latest
```

### For Settlement Service

#### API Contract

SwitchGate expects:

```
POST /api/v1/settle
```

#### Response Format

```json
{
  "success": true,
  "data": {
    "status": "COMPLETED",
    "transactionId": "..."
  }
}
```

#### Docker Run Command

```bash
# Build image
docker build -t settlement-service:latest .

# Run container
docker run -d \
  --name settlement \
  --network switchgate-network \
  -p 8082:8082 \
  -e SPRING_PROFILES_ACTIVE=docker \
  -e DB_URL=jdbc:postgresql://switchgate-postgres:5432/settlementdb \
  -e DB_USERNAME=postgres \
  -e DB_PASSWORD=secret \
  settlement-service:latest
```

---

## Testing & Verification

### 1. Build Images

```bash
# SwitchGate
cd /path/to/switchgate
docker build -t switchgate:latest .

# Ledger
cd /path/to/ledger
docker build -t ledger:latest .

# Settlement
cd /path/to/settlement
docker build -t settlement:latest .
```

### 2. Start Infrastructure

```bash
# From SwitchGate directory
cd /path/to/switchgate
docker-compose up -d postgres redis rabbitmq
```

### 3. Start Services

```bash
# Start Ledger
docker run -d --name ledger --network switchgate-network \
  -p 8081:8081 -e SPRING_PROFILES_ACTIVE=docker ledger:latest

# Start Settlement
docker run -d --name settlement --network switchgate-network \
  -p 8082:8082 -e SPRING_PROFILES_ACTIVE=docker settlement:latest

# Start SwitchGate (from its compose file)
docker-compose up -d switchgate
```

### 4. Verify Connectivity

```bash
# Check all containers are running
docker-compose ps

# Test health endpoints
curl http://localhost:8080/actuator/health  # SwitchGate
curl http://localhost:8081/actuator/health  # Ledger
curl http://localhost:8082/actuator/health  # Settlement

# Test from within SwitchGate container
docker exec -it switchgate-app wget -O- http://ledger:8081/actuator/health
docker exec -it switchgate-app wget -O- http://settlement:8082/actuator/health
```

### 5. End-to-End Test

```bash
# Create a test transaction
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

## Troubleshooting

### Issue: Services Can't Connect

**Symptom:** `Connection refused` or `Unknown host`

**Solution:**
```bash
# Check network
docker network ls
docker network inspect switchgate-network

# Verify containers are on the network
docker network connect switchgate-network <container-name>

# Test connectivity
docker exec -it switchgate-app ping ledger
```

### Issue: Database Connection Failed

**Symptom:** `Connection to localhost:5432 refused`

**Solution:**
```bash
# Wrong: localhost refers to container itself
spring.datasource.url=jdbc:postgresql://localhost:5432/db

# Correct: use service name
spring.datasource.url=jdbc:postgresql://postgres:5432/db
```

### Issue: Port Already in Use

**Symptom:** `Bind for 0.0.0.0:8081 failed: port is already allocated`

**Solution:**
```bash
# Find and stop conflicting container
docker ps | grep 8081
docker stop <container-id>

# Or change port mapping
# In docker-compose.yml or run command:
-p 8083:8081  # Maps host:8083 to container:8081
```

### Issue: Health Check Failing

**Symptom:** Container keeps restarting

**Solution:**
```bash
# Check logs
docker logs <container-name>

# Verify actuator is enabled
curl http://localhost:8081/actuator/health

# Adjust health check in Dockerfile if needed
HEALTHCHECK --interval=60s --start-period=120s ...
```

---

## Quick Reference

### Essential Commands

```bash
# Build and start everything
docker-compose up -d --build

# View logs
docker-compose logs -f

# Stop all services
docker-compose down

# Stop and remove volumes (fresh start)
docker-compose down -v

# Scale a service
docker-compose up -d --scale switchgate=3

# Execute command in container
docker exec -it <container-name> sh

# Inspect network
docker network inspect switchgate-network
```

### Environment Variable Reference

| Variable | Description | Example |
|----------|-------------|---------|
| `SPRING_PROFILES_ACTIVE` | Spring profile | `docker` |
| `DB_URL` | Database URL | `jdbc:postgresql://postgres:5432/db` |
| `DB_USERNAME` | Database user | `postgres` |
| `DB_PASSWORD` | Database password | `secret` |
| `SERVER_PORT` | Application port | `8081` |
| `LOGGING_LEVEL` | Log verbosity | `INFO` |

---

## Questions & Support

For questions or issues:

1. Check service logs: `docker-compose logs -f <service-name>`
2. Verify network: `docker network inspect switchgate-network`
3. Review this guide and SwitchGate's `RESILIENCE4J_IMPLEMENTATION.md`

---

**End of Guide**
