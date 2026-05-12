# Sunday School Finance — Implementation Overview

## What This Project Is

A single-admin backend that manages Sunday School contribution finances. Parents pay via M-Pesa
(C2B PayBill or admin-initiated STK Push). The backend auto-allocates funds across children,
routes birthday donations to a special fund, sends SMS confirmations, and flags ambiguous
payments for admin triage. The admin resolves edge cases through a protected REST API consumed
by a Next.js frontend.

---

## Technology Stack

| Concern | Technology |
|---|---|
| Framework | Spring Boot (version declared in `pom.xml`) |
| Language | Java 17 (as scaffolded) |
| Database | PostgreSQL 16 |
| ORM | Spring Data JPA / Hibernate |
| Security | Spring Security + JWT (JJWT 0.12.x) |
| Build | Maven 3.9.x |
| HTTP Client | Spring WebFlux WebClient (for Daraja API calls) |
| SMS | Africa's Talking Java SDK |
| Password Hashing | BCrypt (Spring Security) |
| Validation | Jakarta Bean Validation |
| Migrations | Flyway 10.x |
| Containerisation | Docker + Docker Compose |
| Testing | JUnit 5 + Mockito |

**Base package:** `com.newton.sundayschool`

---

## Project Structure (Target)

```
src/main/java/com/newton/sundayschool/
│
├── SundayschoolApplication.java
│
├── config/
│   ├── SecurityConfig.java
│   ├── JwtConfig.java
│   ├── MpesaConfig.java
│   ├── AfricasTalkingConfig.java
│   └── WebClientConfig.java
│
├── controller/
│   ├── AuthController.java
│   ├── ChildController.java
│   ├── ParentController.java
│   ├── PaymentController.java
│   ├── AllocationController.java
│   ├── TriageController.java
│   ├── ExpenseController.java
│   ├── ReportController.java
│   ├── DashboardController.java
│   ├── BirthdayController.java
│   └── MpesaController.java
│
├── service/
│   ├── AuthService.java
│   ├── ChildService.java
│   ├── ParentService.java
│   ├── PaymentService.java
│   ├── AllocationEngine.java
│   ├── AllocationService.java
│   ├── TriageService.java
│   ├── StkPushService.java
│   ├── MpesaCallbackService.java
│   ├── ExpenseService.java
│   ├── ReportService.java
│   ├── DashboardService.java
│   ├── BirthdayService.java
│   └── SmsService.java
│
├── repository/
│   ├── AdminRepository.java
│   ├── RefreshTokenRepository.java
│   ├── ParentRepository.java
│   ├── ChildRepository.java
│   ├── PaymentRepository.java
│   ├── AllocationRepository.java
│   ├── ExpenseRepository.java
│   └── SpecialFundRepository.java
│
├── model/
│   ├── Admin.java
│   ├── RefreshToken.java
│   ├── Parent.java
│   ├── Child.java
│   ├── Payment.java
│   ├── Allocation.java
│   ├── Expense.java
│   └── SpecialFund.java
│
├── dto/
│   ├── request/
│   │   ├── LoginRequest.java
│   │   ├── RefreshTokenRequest.java
│   │   ├── CreateChildRequest.java
│   │   ├── UpdateChildRequest.java
│   │   ├── ManualAllocationRequest.java
│   │   ├── StkPushRequest.java
│   │   ├── CreateExpenseRequest.java
│   │   ├── MpesaC2bConfirmation.java
│   │   └── MpesaStkCallback.java
│   └── response/
│       ├── AuthResponse.java
│       ├── ChildResponse.java
│       ├── ParentResponse.java
│       ├── PaymentResponse.java
│       ├── AllocationResponse.java
│       ├── TriagePaymentResponse.java
│       ├── ExpenseResponse.java
│       ├── DashboardResponse.java
│       ├── ReportResponse.java
│       └── BirthdayResponse.java
│
├── security/
│   ├── JwtTokenProvider.java
│   ├── JwtAuthFilter.java
│   └── AdminUserDetailsService.java
│
├── exception/
│   ├── GlobalExceptionHandler.java
│   ├── ResourceNotFoundException.java
│   ├── DuplicateTransactionException.java
│   ├── AllocationException.java
│   └── MpesaException.java
│
└── util/
    ├── PhoneNormalizer.java
    └── DateUtil.java
```

```
src/main/resources/
├── application.yml
├── application-dev.yml
├── application-prod.yml
└── db/migration/
    ├── V1__create_admin.sql
    ├── V2__create_parents_children.sql
    ├── V3__create_payments_allocations.sql
    ├── V4__create_expenses.sql
    ├── V5__create_special_funds.sql
    ├── V6__create_refresh_tokens.sql
    └── V7__seed_admin.sql
```

---

## Database Entity Relationships

```
admin ──< refresh_tokens

parents ──< children
parents ──< payments

payments ──< allocations >── children
payments ──< special_fund_transactions >── special_funds

expenses (standalone — admin-managed)
```

---

## API Surface Summary

| Domain | Endpoints |
|---|---|
| Auth | POST /api/auth/login · /refresh · /logout |
| Children | GET/POST/PUT/DELETE /api/children |
| Parents | GET/PUT /api/parents |
| Payments | GET /api/payments · POST /api/payments/stk-push |
| Allocations | GET /api/allocations |
| Triage | GET /api/triage · POST /api/triage/resolve |
| Expenses | GET/POST/DELETE /api/expenses |
| Dashboard | GET /api/dashboard |
| Reports | GET /api/reports/summary · /monthly · /child/{id} · /parent/{id} |
| Birthdays | GET /api/birthdays · /api/birthdays/fund |
| M-Pesa webhooks (public) | POST /api/mpesa/c2b/validate · /confirm · /stk/callback |

---

## Implementation Workflows

Workflows must be followed in order. Each workflow's prerequisites are listed in its file.

| # | File | Delivers |
|---|---|---|
| 01 | `WF-01-project-scaffold.md` | Maven deps, application.yml, Docker Compose |
| 02 | `WF-02-database-migrations.md` | All Flyway SQL migrations + schema |
| 03 | `WF-03-jpa-entities.md` | All JPA entity classes |
| 04 | `WF-04-repositories.md` | All Spring Data JPA repositories |
| 05 | `WF-05-authentication.md` | JWT auth: login, refresh, logout + Spring Security |
| 06 | `WF-06-children-and-parents.md` | Children & Parents CRUD API |
| 07 | `WF-07-allocation-engine.md` | AllocationEngine core decision logic |
| 08 | `WF-08-mpesa-c2b-webhooks.md` | M-Pesa C2B validation + confirmation webhooks |
| 09 | `WF-09-payments-and-triage.md` | Payments API + triage queue + manual resolution |
| 10 | `WF-10-stk-push.md` | STK Push initiation + callback handling |
| 11 | `WF-11-sms-integration.md` | Africa's Talking SMS (all templates, async dispatch) |
| 12 | `WF-12-expenses.md` | Expenses CRUD |
| 13 | `WF-13-birthday-fund.md` | Birthday fund routing, balance, birthday display |
| 14 | `WF-14-reports-and-dashboard.md` | Reports + Dashboard aggregate APIs |
| 15 | `WF-15-exception-handling.md` | Global exception handler + all custom exceptions |
| 16 | `WF-16-docker-and-deployment.md` | Docker image, Compose, prod config, hardening |

---

## Security Rules (Apply Throughout)

- All `/api/**` endpoints require `Authorization: Bearer <accessToken>` **except**:
  - `POST /api/auth/login`
  - `POST /api/auth/refresh`
  - `POST /api/mpesa/**` (IP-allowlisted instead)
- M-Pesa webhook endpoints validated by Safaricom source IP, not JWT.
- Phone numbers stored and compared as `254XXXXXXXXX` (no `+`, no leading `0`).
- All M-Pesa transactions are idempotent — duplicate callbacks ignored by `mpesa_ref` uniqueness check.
- JWT access tokens expire in 15 minutes. Refresh tokens expire in 7 days and are stored as SHA-256 hashes.
- BCrypt strength 12 for admin password.
- SMS failures never propagate — `@Async`, catch and log as WARN only.
- `AllocationService.processAllocation()` is `@Transactional` — any failure rolls back the entire payment ingestion.
