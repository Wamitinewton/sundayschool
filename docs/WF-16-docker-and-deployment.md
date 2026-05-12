# WF-16 — Docker, Security Hardening & Deployment

## Goal
Harden the application for production: IP allowlist for M-Pesa webhooks, rate limiting on
auth endpoints, structured logging, production Docker image, and a deployment checklist.

## Prerequisites
- All previous workflows complete.
- The application starts and all endpoints are functional.

---

## Step 1 — IP Allowlist for M-Pesa Webhook Endpoints

Safaricom calls webhook endpoints from known IP ranges. In production, only requests from
Safaricom IPs should reach `POST /api/mpesa/**`.

### Option A — Application-Level Filter (No Reverse Proxy Required)

Create a servlet filter that checks the source IP for all `/api/mpesa/**` requests:

```java
package com.newton.sundayschool.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.util.List;

@Component
@Order(1)
public class MpesaIpFilter implements Filter {

    @Value("${mpesa.allowed-ips:196.201.214.0/24,196.201.216.0/24}")
    private List<String> allowedCidrs;

    @Value("${mpesa.environment:sandbox}")
    private String environment;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        String path = httpRequest.getRequestURI();

        if (path.startsWith("/api/mpesa/") && "production".equalsIgnoreCase(environment)) {
            String remoteAddr = getClientIp(httpRequest);
            if (!isAllowed(remoteAddr)) {
                ((HttpServletResponse) response).sendError(403, "Forbidden");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private String getClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        return (forwarded != null) ? forwarded.split(",")[0].trim() : request.getRemoteAddr();
    }

    private boolean isAllowed(String ip) {
        // In sandbox mode or if no CIDRs configured — allow all
        if (allowedCidrs == null || allowedCidrs.isEmpty()) return true;
        return allowedCidrs.stream().anyMatch(cidr -> isInCidr(ip, cidr));
    }

    private boolean isInCidr(String ip, String cidr) {
        try {
            String[] parts = cidr.split("/");
            String network = parts[0];
            int prefix = Integer.parseInt(parts[1]);
            int ipInt = ipToInt(ip);
            int netInt = ipToInt(network);
            int mask = prefix == 0 ? 0 : 0xFFFFFFFF << (32 - prefix);
            return (ipInt & mask) == (netInt & mask);
        } catch (Exception e) {
            return false;
        }
    }

    private int ipToInt(String ip) {
        String[] parts = ip.split("\\.");
        int result = 0;
        for (String part : parts) result = (result << 8) | Integer.parseInt(part);
        return result;
    }
}
```

Add to `application.yml`:
```yaml
mpesa:
  allowed-ips:
    - 196.201.214.0/24
    - 196.201.216.0/24
```

In `application-dev.yml`, override to skip the allowlist:
```yaml
mpesa:
  environment: sandbox
  allowed-ips: []
```

### Option B — Nginx / Reverse Proxy (Recommended for Production)

Configure Nginx to only forward `/api/mpesa/**` from Safaricom IPs:
```nginx
location /api/mpesa/ {
    allow 196.201.214.0/24;
    allow 196.201.216.0/24;
    deny all;
    proxy_pass http://backend:8080;
}
```

---

## Step 2 — Rate Limiting on Auth Endpoints

Prevent brute-force attacks on `POST /api/auth/login`.

### Using Bucket4j (In-Memory, No Redis Required for Single Instance)

Add to `pom.xml`:
```xml
<dependency>
    <groupId>com.bucket4j</groupId>
    <artifactId>bucket4j-core</artifactId>
    <version>8.10.1</version>
</dependency>
```

Create a `RateLimitFilter`:
```java
package com.newton.sundayschool.config;

import io.github.bucket4j.*;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Order(2)
public class RateLimitFilter implements Filter {

    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    private Bucket newBucket() {
        return Bucket.builder()
                .addLimit(Bandwidth.classic(5, Refill.intervally(5, Duration.ofMinutes(15))))
                .build();
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;

        if ("POST".equals(request.getMethod()) &&
                "/api/auth/login".equals(request.getRequestURI())) {
            String ip = request.getRemoteAddr();
            Bucket bucket = buckets.computeIfAbsent(ip, k -> newBucket());
            if (!bucket.tryConsume(1)) {
                ((HttpServletResponse) res).setStatus(429);
                ((HttpServletResponse) res).setContentType("application/json");
                ((HttpServletResponse) res).getWriter()
                        .write("{\"status\":429,\"error\":\"Too many login attempts. Try again in 15 minutes.\"}");
                return;
            }
        }
        chain.doFilter(req, res);
    }
}
```

---

## Step 3 — Structured Logging

Configure JSON structured logging for production:

Add to `pom.xml`:
```xml
<dependency>
    <groupId>net.logstash.logback</groupId>
    <artifactId>logstash-logback-encoder</artifactId>
    <version>7.4</version>
</dependency>
```

Create `src/main/resources/logback-spring.xml`:
```xml
<?xml version="1.0" encoding="UTF-8"?>
<configuration>
    <springProfile name="prod">
        <appender name="JSON" class="ch.qos.logback.core.ConsoleAppender">
            <encoder class="net.logstash.logback.encoder.LogstashEncoder"/>
        </appender>
        <root level="INFO">
            <appender-ref ref="JSON"/>
        </root>
    </springProfile>
    <springProfile name="!prod">
        <appender name="CONSOLE" class="ch.qos.logback.core.ConsoleAppender">
            <encoder>
                <pattern>%d{yyyy-MM-dd HH:mm:ss} [%thread] %-5level %logger{36} - %msg%n</pattern>
            </encoder>
        </appender>
        <root level="INFO">
            <appender-ref ref="CONSOLE"/>
        </root>
    </springProfile>
</configuration>
```

---

## Step 4 — Production Dockerfile

Update `Dockerfile` with JVM tuning for containerised deployment:

```dockerfile
FROM eclipse-temurin:17-jdk-alpine AS build
WORKDIR /app
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw dependency:go-offline -q
COPY src src
RUN ./mvnw package -DskipTests -q

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S appgroup && adduser -S appuser -G appgroup
COPY --from=build /app/target/*.jar app.jar
USER appuser
EXPOSE 8080

ENV JAVA_OPTS="-Xms256m -Xmx512m -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"
ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar app.jar"]
```

---

## Step 5 — Production `docker-compose.prod.yml`

For production or staging reference only — actual secrets should come from environment
variables or a secret manager, not this file.

```yaml
services:
  db:
    image: postgres:16
    restart: unless-stopped
    environment:
      POSTGRES_DB: ${DB_NAME}
      POSTGRES_USER: ${DB_USER}
      POSTGRES_PASSWORD: ${DB_PASSWORD}
    volumes:
      - pgdata:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${DB_USER} -d ${DB_NAME}"]
      interval: 10s
      timeout: 5s
      retries: 5

  backend:
    image: sundayschool-backend:latest
    restart: unless-stopped
    depends_on:
      db:
        condition: service_healthy
    environment:
      DB_HOST: db
      DB_PORT: 5432
      DB_NAME: ${DB_NAME}
      DB_USER: ${DB_USER}
      DB_PASSWORD: ${DB_PASSWORD}
      JWT_SECRET: ${JWT_SECRET}
      MPESA_CONSUMER_KEY: ${MPESA_CONSUMER_KEY}
      MPESA_CONSUMER_SECRET: ${MPESA_CONSUMER_SECRET}
      MPESA_SHORTCODE: ${MPESA_SHORTCODE}
      MPESA_PASSKEY: ${MPESA_PASSKEY}
      MPESA_ENV: production
      APP_BASE_URL: ${APP_BASE_URL}
      AT_API_KEY: ${AT_API_KEY}
      AT_USERNAME: ${AT_USERNAME}
      AT_SENDER_ID: ${AT_SENDER_ID}
      AT_ENV: production
      SPRING_PROFILES_ACTIVE: prod
      FRONTEND_ORIGIN: ${FRONTEND_ORIGIN}
    ports:
      - "8080:8080"

volumes:
  pgdata:
```

---

## Step 6 — Pre-Deployment Checklist

Before going live, verify each item:

### Security
- [ ] `JWT_SECRET` is at least 256 bits (generated with `openssl rand -base64 32`)
- [ ] Admin password in `V7__seed_admin.sql` has been changed from the default
- [ ] `MPESA_ENV` is set to `production`
- [ ] `AT_ENV` is set to `production`
- [ ] `APP_BASE_URL` is an `https://` URL (Safaricom rejects plain HTTP)
- [ ] M-Pesa webhook IP allowlist is active (not sandbox mode)
- [ ] `spring.jpa.show-sql` is `false` in prod profile
- [ ] CORS origin is set to the real frontend domain, not `localhost`

### M-Pesa
- [ ] C2B URLs registered with Safaricom via `POST /api/mpesa/register-urls`
- [ ] Sandbox tests confirmed: C2B confirmation, STK push, birthday fund, triage
- [ ] Daraja credentials are for production app, not sandbox

### Database
- [ ] Flyway migrations run cleanly on the production DB
- [ ] Admin account seeded and password changed
- [ ] PostgreSQL connection pool settings tuned (`maximum-pool-size`)

### Monitoring
- [ ] Application logs are being collected (JSON format in prod profile)
- [ ] Health check endpoint `GET /actuator/health` is accessible (add spring-boot-starter-actuator)

### Actuator (Optional but Recommended)
Add to `pom.xml`:
```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```

Add to `application-prod.yml`:
```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info
  endpoint:
    health:
      show-details: never
```

---

## Acceptance Criteria

- `docker compose up` (dev) starts the full stack in under 60 seconds.
- `docker compose -f docker-compose.prod.yml up` (with env vars set) starts the prod stack.
- `POST /api/auth/login` more than 5 times in 15 minutes from the same IP returns `429`.
- In production mode, `POST /api/mpesa/c2b/confirm` from a non-Safaricom IP returns `403`.
- `GET /actuator/health` returns `{"status":"UP"}`.
- Application logs in prod profile are JSON-structured (one JSON object per line).
- `mvn test` passes all unit tests before the Docker image is built.
