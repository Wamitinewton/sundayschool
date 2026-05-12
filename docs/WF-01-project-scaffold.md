# WF-01 — Project Scaffold

## Goal
Add all required Maven dependencies, configure `application.yml` for all profiles, create a
`docker-compose.yml` for local development, and enable async execution and scheduling.

## Prerequisites
- None. This is the first workflow.

---

## Step 1 — Update `pom.xml`

Replace the existing `pom.xml` with one that includes all required dependencies. The base package
is `com.newton.sundayschool`. Keep the Spring Boot parent version already declared in the file.

Required dependencies to add:

```xml
<!-- Core web + JPA + security + validation -->
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-web</artifactId>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-data-jpa</artifactId>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-security</artifactId>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-validation</artifactId>
</dependency>

<!-- WebFlux (WebClient for Daraja outbound HTTP) -->
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-webflux</artifactId>
</dependency>

<!-- PostgreSQL driver -->
<dependency>
  <groupId>org.postgresql</groupId>
  <artifactId>postgresql</artifactId>
  <scope>runtime</scope>
</dependency>

<!-- Flyway for DB migrations -->
<dependency>
  <groupId>org.flywaydb</groupId>
  <artifactId>flyway-core</artifactId>
</dependency>
<dependency>
  <groupId>org.flywaydb</groupId>
  <artifactId>flyway-database-postgresql</artifactId>
</dependency>

<!-- JWT — JJWT 0.12.x -->
<dependency>
  <groupId>io.jsonwebtoken</groupId>
  <artifactId>jjwt-api</artifactId>
  <version>0.12.6</version>
</dependency>
<dependency>
  <groupId>io.jsonwebtoken</groupId>
  <artifactId>jjwt-impl</artifactId>
  <version>0.12.6</version>
  <scope>runtime</scope>
</dependency>
<dependency>
  <groupId>io.jsonwebtoken</groupId>
  <artifactId>jjwt-jackson</artifactId>
  <version>0.12.6</version>
  <scope>runtime</scope>
</dependency>

<!-- Africa's Talking SMS -->
<dependency>
  <groupId>com.africastalking</groupId>
  <artifactId>core</artifactId>
  <version>3.4.4</version>
</dependency>

<!-- Lombok -->
<dependency>
  <groupId>org.projectlombok</groupId>
  <artifactId>lombok</artifactId>
  <optional>true</optional>
</dependency>

<!-- Testing -->
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-test</artifactId>
  <scope>test</scope>
</dependency>
<dependency>
  <groupId>org.springframework.security</groupId>
  <artifactId>spring-security-test</artifactId>
  <scope>test</scope>
</dependency>
```

Also add the Lombok annotation processor in `<build>`:
```xml
<plugin>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-maven-plugin</artifactId>
  <configuration>
    <excludes>
      <exclude>
        <groupId>org.projectlombok</groupId>
        <artifactId>lombok</artifactId>
      </exclude>
    </excludes>
  </configuration>
</plugin>
```

---

## Step 2 — Replace `src/main/resources/application.yaml` → `application.yml`

Rename the existing `application.yaml` to `application.yml` and replace its contents:

```yaml
spring:
  application:
    name: sundayschool
  datasource:
    url: jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${DB_NAME:sundayschool}
    username: ${DB_USER:ssadmin}
    password: ${DB_PASSWORD:secret}
    hikari:
      maximum-pool-size: 10
      minimum-idle: 2
  jpa:
    hibernate:
      ddl-auto: validate
    show-sql: false
    properties:
      hibernate.dialect: org.hibernate.dialect.PostgreSQLDialect
      hibernate.format_sql: true
  flyway:
    enabled: true
    locations: classpath:db/migration

server:
  port: ${PORT:8080}

jwt:
  secret: ${JWT_SECRET:changeme-replace-in-prod-min-256-bits}
  access-token-expiry-ms: 900000
  refresh-token-expiry-days: 7

mpesa:
  consumer-key: ${MPESA_CONSUMER_KEY:sandbox_key}
  consumer-secret: ${MPESA_CONSUMER_SECRET:sandbox_secret}
  shortcode: ${MPESA_SHORTCODE:174379}
  passkey: ${MPESA_PASSKEY:sandbox_passkey}
  environment: ${MPESA_ENV:sandbox}
  callback-base-url: ${APP_BASE_URL:https://your-ngrok-url.io}

africastalking:
  api-key: ${AT_API_KEY:sandbox}
  username: ${AT_USERNAME:sandbox}
  sender-id: ${AT_SENDER_ID:SUNDAYSCH}
  environment: ${AT_ENV:sandbox}

logging:
  level:
    com.newton.sundayschool: INFO
    org.hibernate.SQL: WARN
    org.flywaydb: INFO
```

---

## Step 3 — Create `src/main/resources/application-dev.yml`

```yaml
spring:
  jpa:
    show-sql: true
    properties:
      hibernate.format_sql: true

logging:
  level:
    com.newton.sundayschool: DEBUG
    org.hibernate.SQL: DEBUG
    org.hibernate.type.descriptor.sql.BasicBinder: TRACE
```

---

## Step 4 — Create `src/main/resources/application-prod.yml`

```yaml
spring:
  datasource:
    hikari:
      maximum-pool-size: 20
      minimum-idle: 5
      connection-timeout: 30000
      idle-timeout: 600000
      max-lifetime: 1800000

server:
  compression:
    enabled: true
    mime-types: application/json

logging:
  level:
    com.newton.sundayschool: INFO
    root: WARN
```

---

## Step 5 — Create `src/main/resources/db/migration/` directory

Create the directory. Flyway will look here for migration scripts. Add a `.gitkeep` placeholder
only — actual SQL files are created in WF-02.

---

## Step 6 — Annotate Main Application Class

Update `SundayschoolApplication.java` to enable scheduling and async execution:

```java
package com.newton.sundayschool;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableAsync
@EnableScheduling
public class SundayschoolApplication {
    public static void main(String[] args) {
        SpringApplication.run(SundayschoolApplication.class, args);
    }
}
```

---

## Step 7 — Create `docker-compose.yml` in project root

```yaml
services:
  db:
    image: postgres:16
    environment:
      POSTGRES_DB: sundayschool
      POSTGRES_USER: ssadmin
      POSTGRES_PASSWORD: secret
    ports:
      - "5432:5432"
    volumes:
      - pgdata:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ssadmin -d sundayschool"]
      interval: 10s
      timeout: 5s
      retries: 5

  backend:
    build: .
    ports:
      - "8080:8080"
    depends_on:
      db:
        condition: service_healthy
    environment:
      DB_HOST: db
      DB_PORT: 5432
      DB_NAME: sundayschool
      DB_USER: ssadmin
      DB_PASSWORD: secret
      JWT_SECRET: change-me-generate-with-openssl-rand-base64-32
      MPESA_CONSUMER_KEY: sandbox_key
      MPESA_CONSUMER_SECRET: sandbox_secret
      MPESA_SHORTCODE: "174379"
      MPESA_PASSKEY: sandbox_passkey
      MPESA_ENV: sandbox
      APP_BASE_URL: https://your-ngrok-url.io
      AT_API_KEY: sandbox
      AT_USERNAME: sandbox
      AT_SENDER_ID: SUNDAYSCH
      AT_ENV: sandbox
      SPRING_PROFILES_ACTIVE: dev

volumes:
  pgdata:
```

---

## Step 8 — Create `Dockerfile` in project root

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
ENTRYPOINT ["java", "-jar", "app.jar"]
```

---

## Acceptance Criteria

- `mvn dependency:resolve` completes without errors.
- `docker compose up db` starts PostgreSQL and it becomes healthy.
- `mvn spring-boot:run -Dspring-boot.run.profiles=dev` starts the application
  (it will fail on Flyway until WF-02 is done — that is expected).
- All created files are in the correct locations.
