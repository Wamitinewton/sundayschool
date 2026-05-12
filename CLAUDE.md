# CLAUDE.md — Sunday School Finance Backend

## Project Identity

Spring Boot REST API for a Sunday School contribution management system. Parents pay via
M-Pesa; the backend allocates funds to children, handles a birthday special fund, and exposes
an admin API consumed by a Next.js frontend.

- **Base package:** `com.newton.sundayschool`
- **Java:** 17
- **Framework:** Spring Boot (version in `pom.xml`)
- **Database:** PostgreSQL 16 — Flyway manages all schema changes
- **Implementation reference:** `docs/OVERVIEW.md` and `docs/WF-*.md`

---

## Architecture Rules

### Separation of Concerns

Every class has exactly one responsibility. The layer boundaries are strict:

| Layer | Responsibility | Must Not |
|---|---|---|
| `controller/` | Deserialise request, call one service method, serialise response | Contain business logic or touch repositories |
| `service/` | Business logic, orchestration, transactions | Know about HTTP, `HttpServletRequest`, or response codes |
| `repository/` | Database queries only — JPQL or native SQL | Contain any business logic |
| `model/` | JPA entity mapping | Contain business logic or service calls |
| `dto/` | Data shapes for request/response | Reference entities directly |
| `config/` | Spring bean wiring, property binding | Contain business logic |
| `security/` | Auth filters, token logic | Contain business logic beyond auth |
| `util/` | Pure, stateless helper functions | Call services or repositories |
| `exception/` | Custom exception types and global handler | Contain recovery logic |

Controllers call services. Services call repositories and other services. Repositories call
the database. No layer skips over another.

### Transaction Boundaries

- `@Transactional` lives on **service methods only** — never on controllers or repositories.
- Read-only queries use `@Transactional(readOnly = true)`.
- `AllocationService.processAllocation()` is the canonical example: one transaction covers
  payment persistence, allocation, fund update, and status change. If any step fails,
  everything rolls back.

### Async Operations

- `SmsService` methods are `@Async`. SMS failure must **never** propagate to the caller or
  affect a transaction that has already committed.
- Any `@Async` method catches all exceptions internally and logs at `WARN`.

---

## Code Style

### General

- Write code that reads like prose. Method names describe the action; variable names describe
  the thing. No abbreviations except universally understood ones (`id`, `dto`, `url`).
- Prefer immutability. Use `final` on fields wherever possible. Prefer records for pure data
  structures with no behaviour.
- Never use raw types. Always parameterise generics.
- Do not suppress warnings with `@SuppressWarnings` unless you add a comment explaining why
  (this is one of the rare cases where a comment is acceptable).

### Naming Conventions

| Element | Convention | Example |
|---|---|---|
| Classes | `PascalCase` | `AllocationEngine` |
| Methods | `camelCase`, verb-first | `processAllocation`, `findByPhone` |
| Variables | `camelCase` | `phoneNumber`, `flagReason` |
| Constants | `UPPER_SNAKE_CASE` | `UNKNOWN_PHONE` |
| DB columns | `snake_case` (in SQL only) | `phone_number`, `mpesa_ref` |
| Packages | lowercase, no underscores | `com.newton.sundayschool.service` |

### Comments

**Default: no comments.** The code should be self-explanatory through naming.

Write a comment only when:
- The algorithm has a non-obvious invariant (e.g., why the remainder always goes to the first
  child in the split).
- A workaround exists for a specific external system quirk (e.g., why Safaricom's TransTime
  parse has a fallback).
- A constraint is not visible from the code itself (e.g., a Safaricom 5-second response SLA).

Never write:
- Javadoc on every method.
- Comments that restate what the code already says (`// save the payment`).
- TODO/FIXME comments in committed code — open a task instead.
- Author tags, date tags, or change-log comments.

---

## Lombok

Use Lombok to eliminate boilerplate. The approved annotations are:

- `@Getter`, `@Setter` — on entity and config classes
- `@Data` — on DTOs only
- `@Builder` — on entities and DTOs
- `@NoArgsConstructor`, `@AllArgsConstructor` — on entities and DTOs as needed
- `@RequiredArgsConstructor` — on services and controllers (constructor injection)
- `@Slf4j` — on any class that logs

Do **not** use `@Data` on JPA entities — it generates `equals`/`hashCode` based on all fields,
which breaks Hibernate proxies. Use `@Getter @Setter @Builder` instead.

---

## Spring Boot Patterns

### Dependency Injection

Always use **constructor injection** via `@RequiredArgsConstructor`. Never use field injection
(`@Autowired` on a field). Never use setter injection.

```java
// Correct
@Service
@RequiredArgsConstructor
public class ChildService {
    private final ChildRepository childRepository;
    private final ParentService parentService;
}

// Wrong — never do this
@Service
public class ChildService {
    @Autowired
    private ChildRepository childRepository;
}
```

### Configuration Properties

Bind external configuration via `@ConfigurationProperties`. Do not scatter `@Value` annotations
for multi-property configs. Use `@Value` only for single, isolated properties.

### Controllers

- Annotate with `@RestController` and `@RequestMapping` at class level.
- Return `ResponseEntity<T>` — never return the raw type.
- Validate all request bodies with `@Valid`. Put validation constraints in the DTO, not the
  controller or service.
- Keep controller methods to 5 lines or fewer. The controller's job is routing, not logic.

### Services

- One public method per business operation.
- Package-private helper methods for internal use.
- Annotate the class with `@Service` and `@Slf4j`.
- Throw domain exceptions (`ResourceNotFoundException`, `AllocationException`) — never throw
  HTTP-layer exceptions from a service.

### Repositories

- Extend `JpaRepository<Entity, UUID>`. Do not extend `CrudRepository`.
- Use JPQL for joins and filtering. Use native queries (`nativeQuery = true`) only when
  PostgreSQL-specific functions are needed (`DATE_TRUNC`, `EXTRACT`, etc.).
- Name custom query methods to describe their intent, not their SQL mechanics:
  `findByPhoneNumber` not `selectWherePhone`.

### Exception Handling

- All exceptions bubble up to `GlobalExceptionHandler` in `exception/`.
- Services throw specific exceptions (`ResourceNotFoundException`, `AllocationException`, etc.).
- `GlobalExceptionHandler` maps them to HTTP responses with a consistent `ErrorResponse` JSON.
- M-Pesa webhook handlers (`POST /api/mpesa/**`) must **always** return `200` — internal
  exceptions are caught in the controller, logged, and swallowed.

---

## Database Rules

### Schema Changes

All schema changes go through **Flyway migrations only**. Never modify a table with Hibernate
`ddl-auto`. The setting stays `validate` — Flyway runs first, Hibernate validates after.

Migration file naming: `V{n}__{description}.sql` (double underscore, snake_case description).
Once committed, a migration file is **immutable** — never edit it. Create a new migration
to fix a mistake.

### Entities

- Primary keys are `UUID`, generated by the application (`@GeneratedValue(strategy = GenerationType.UUID)`).
- All timestamps are `TIMESTAMPTZ` in the DB and `OffsetDateTime` in Java.
- Dates without time (DOB, expense date) are `DATE` in DB and `LocalDate` in Java.
- Money values are `NUMERIC(12,2)` in DB and `BigDecimal` in Java. Never use `double` or
  `float` for money.
- Use `@PrePersist` and `@PreUpdate` for `createdAt`/`updatedAt` — do not rely on DB defaults
  alone.
- Fetch strategy: `FetchType.LAZY` on all associations. Never use `EAGER` — it causes
  uncontrolled N+1 queries.

### Phone Numbers

All phone numbers entering the system are normalised to `254XXXXXXXXX` format via
`PhoneNormalizer.normalise()` **before** any DB read or write. This is non-negotiable —
it is the primary M-Pesa matching key.

### Queries

- Never compute aggregates in memory. Use `@Query` with `SUM`, `COUNT`, `DATE_TRUNC` in SQL.
- Paginate all list endpoints using Spring Data `Pageable`. Never return an unbounded list
  from a REST endpoint.
- Use `@Transactional(readOnly = true)` on all read-only service methods.

---

## M-Pesa Integration Rules

- **Idempotency is mandatory.** Every webhook handler checks `existsByMpesaRef(transId)`
  before processing. Duplicate callbacks are silently ignored with a `200` response.
- **Never reject at validation.** `POST /api/mpesa/c2b/validate` always returns
  `ResultCode: "0"`. Edge cases are handled as `UNALLOCATED` in our system.
- **5-second SLA.** The C2B confirmation endpoint must respond within 5 seconds. SMS is async.
  Any slow processing must be offloaded.
- **OAuth tokens are cached.** `DarajaTokenService` caches the token and refreshes 60 seconds
  before expiry via `@Scheduled`. Never fetch a new token per request.
- The `AllocationEngine` is a pure decision service. It reads from the DB but never writes.
  `AllocationService` owns all persistence and is the only writer.

---

## Security Rules

- JWT access tokens expire in 15 minutes. Refresh tokens expire in 7 days, stored as
  SHA-256 hashes — the raw token is never persisted.
- BCrypt strength 12 for password hashing.
- All `/api/**` endpoints require a valid `Authorization: Bearer` header **except**:
  `POST /api/auth/login`, `POST /api/auth/refresh`, `POST /api/mpesa/**`.
- M-Pesa webhook endpoints are secured by IP allowlist (Safaricom CIDRs), not JWT.
- CORS allows only the configured frontend origin. Never use `allowedOrigins("*")`.
- `@Scheduled` token cleanup runs daily at 3am to purge expired refresh token rows.

---

## Testing

### Requirements

Every service method and every non-trivial utility must have test coverage. No workflow is
complete until its tests pass. Tests are not optional.

### What to Test

| Target | Test Type | Tools |
|---|---|---|
| `AllocationEngine` | Unit test — no DB | JUnit 5 + Mockito |
| `PhoneNormalizer` | Unit test | JUnit 5 |
| `DateUtil` | Unit test | JUnit 5 |
| Service layer | Unit test with mocked repos | JUnit 5 + Mockito |
| `AllocationService` (full pipeline) | Integration test | Testcontainers + PostgreSQL |
| Controllers | Slice test | `@WebMvcTest` + MockMvc + `@MockBean` |
| Repositories | Slice test | `@DataJpaTest` + Testcontainers |
| Auth flow | Integration test | `@SpringBootTest` + `TestRestTemplate` |

### Test Structure

```
src/test/java/com/newton/sundayschool/
├── service/
│   ├── AllocationEngineTest.java
│   ├── AllocationServiceTest.java
│   ├── AuthServiceTest.java
│   └── ...
├── controller/
│   ├── ChildControllerTest.java
│   ├── MpesaControllerTest.java
│   └── ...
├── repository/
│   └── PaymentRepositoryTest.java
└── util/
    └── PhoneNormalizerTest.java
```

### Test Rules

- Test class names end with `Test`.
- Method names describe the scenario: `decide_withUnknownPhone_returnsUnallocated`.
- Each test has one assertion or one logical group of related assertions. Do not test
  multiple independent behaviours in one test method.
- Use `@ExtendWith(MockitoExtension.class)` for unit tests. Do not use `@SpringBootTest`
  when a unit test will do.
- Do not use `@Autowired` in tests — use constructor or field injection via `@InjectMocks`.
- Mock the Africa's Talking SDK in all tests — never make real network calls.
- The `AllocationEngine` unit tests must cover every branch in the decision tree documented
  in `docs/WF-07-allocation-engine.md`.

---

## Tools Reference

| Tool | Purpose |
|---|---|
| Spring Boot | Application framework |
| Spring Data JPA + Hibernate | ORM and repository abstraction |
| Spring Security | JWT filter chain, CORS, endpoint protection |
| Spring WebFlux `WebClient` | Outbound HTTP to Daraja API (non-blocking) |
| Flyway | Database migrations — single source of truth for schema |
| JJWT 0.12.x | JWT signing and validation (`Jwts.builder()`, `Jwts.parser()`) |
| Lombok | Boilerplate elimination (`@Builder`, `@Slf4j`, `@RequiredArgsConstructor`) |
| Africa's Talking Java SDK | SMS dispatch |
| Jakarta Bean Validation | Request DTO validation (`@NotBlank`, `@NotNull`, etc.) |
| JUnit 5 + Mockito | Unit and slice testing |
| Testcontainers | Integration tests against real PostgreSQL |
| Docker + Docker Compose | Local development stack and production image |

---

## What Not to Do

- Do not write `System.out.println`. Use `@Slf4j` and the `log` field.
- Do not catch `Exception` in service or engine code unless you re-throw a domain exception or
  it is a deliberate swallow with a log (e.g., SMS failure).
- Do not use `Optional.get()` without an `orElseThrow`. Always provide a meaningful exception.
- Do not return `null` from public service methods. Return `Optional`, an empty list, or throw.
- Do not use `new Date()` or `java.util.Date`. Use `java.time.*` exclusively.
- Do not hardcode credentials, URLs, or environment-specific values. All such values come from
  `application.yml` via `@ConfigurationProperties` or `@Value`.
- Do not modify Flyway migration files after they have been applied. Create a new migration.
- Do not use `@Data` on JPA entities.
- Do not use field injection (`@Autowired` on a field).
- Do not put `@Transactional` on a controller.
- Do not write business logic in a controller.
- Do not let SMS failures affect allocation transactions.
