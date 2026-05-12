# WF-15 — Exception Handling

## Goal
Implement all custom exception classes and the global exception handler so that every error
in the system produces a consistent, well-formed JSON response. This can be done early or
retrofitted — implementing it after WF-09 is the recommended timing so that triage/allocation
errors are already surfaced.

## Prerequisites
- WF-01 (Spring Boot web starter)
- Ideally done after WF-09 so that you can verify each exception type in context.

---

## Step 1 — Custom Exception Classes

All in `com.newton.sundayschool.exception`.

```java
// ResourceNotFoundException.java
package com.newton.sundayschool.exception;
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) { super(message); }
}

// DuplicateTransactionException.java
package com.newton.sundayschool.exception;
public class DuplicateTransactionException extends RuntimeException {
    public DuplicateTransactionException(String message) { super(message); }
}

// AllocationException.java
package com.newton.sundayschool.exception;
public class AllocationException extends RuntimeException {
    public AllocationException(String message) { super(message); }
}

// MpesaException.java
package com.newton.sundayschool.exception;
public class MpesaException extends RuntimeException {
    public MpesaException(String message) { super(message); }
    public MpesaException(String message, Throwable cause) { super(message, cause); }
}
```

---

## Step 2 — Error Response DTO

```java
package com.newton.sundayschool.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.List;

@Data @Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ErrorResponse {
    private int status;
    private String error;
    private List<String> errors;
    private OffsetDateTime timestamp;

    public static ErrorResponse of(int status, String message) {
        return ErrorResponse.builder()
                .status(status)
                .error(message)
                .timestamp(OffsetDateTime.now())
                .build();
    }
}
```

---

## Step 3 — `GlobalExceptionHandler.java`

```java
package com.newton.sundayschool.exception;

import com.newton.sundayschool.dto.response.ErrorResponse;
import io.jsonwebtoken.JwtException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import java.util.stream.Collectors;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorResponse.of(404, ex.getMessage()));
    }

    @ExceptionHandler(AllocationException.class)
    public ResponseEntity<ErrorResponse> handleAllocation(AllocationException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(ErrorResponse.of(422, ex.getMessage()));
    }

    @ExceptionHandler(DuplicateTransactionException.class)
    public ResponseEntity<ErrorResponse> handleDuplicate(DuplicateTransactionException ex) {
        // Return 200 OK to Safaricom — duplicate callbacks must not get error responses
        log.warn("Duplicate transaction: {}", ex.getMessage());
        return ResponseEntity.ok(ErrorResponse.of(200, "Already processed"));
    }

    @ExceptionHandler(MpesaException.class)
    public ResponseEntity<ErrorResponse> handleMpesa(MpesaException ex) {
        log.error("M-Pesa error: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ErrorResponse.of(503, "M-Pesa service unavailable. Please try again."));
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleBadCredentials(BadCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ErrorResponse.of(401, ex.getMessage()));
    }

    @ExceptionHandler(JwtException.class)
    public ResponseEntity<ErrorResponse> handleJwt(JwtException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ErrorResponse.of(401, "Invalid or expired token"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorResponse.of(403, "Access denied"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        var errors = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.toList());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.builder()
                        .status(400)
                        .error("Validation failed")
                        .errors(errors)
                        .timestamp(java.time.OffsetDateTime.now())
                        .build());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ErrorResponse.of(400, ex.getMessage()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(Exception ex) {
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ErrorResponse.of(500, "Internal server error"));
    }
}
```

---

## Step 4 — Wire Exceptions Correctly in Services

Verify the following exceptions are thrown at the right places (they may already be from
earlier workflows — this step is a cross-check):

| Scenario | Exception | Expected HTTP |
|---|---|---|
| Child/Parent/Payment not found | `ResourceNotFoundException` | 404 |
| Triage resolve — amounts don't match | `AllocationException` | 422 |
| Triage resolve — already allocated | `AllocationException` | 422 |
| Daraja API call failure | `MpesaException` | 503 |
| Login with wrong password | `BadCredentialsException` | 401 |
| Refresh with expired token | `BadCredentialsException` | 401 |
| Invalid JWT in Authorization header | Spring Security (401) | 401 |
| Accessing protected route without token | Spring Security (403) | 403 |
| Bean validation failure | `MethodArgumentNotValidException` | 400 |

---

## Step 5 — Spring Security Error Responses

By default Spring Security returns HTML error pages for 401/403. Configure it to return
JSON instead by setting custom entry points in `SecurityConfig`:

```java
.exceptionHandling(ex -> ex
    .authenticationEntryPoint((request, response, authException) -> {
        response.setContentType("application/json");
        response.setStatus(401);
        response.getWriter().write("{\"status\":401,\"error\":\"Authentication required\"}");
    })
    .accessDeniedHandler((request, response, accessDeniedException) -> {
        response.setContentType("application/json");
        response.setStatus(403);
        response.getWriter().write("{\"status\":403,\"error\":\"Access denied\"}");
    })
)
```

---

## Acceptance Criteria

- `GET /api/children/{nonExistentId}` returns `{"status":404,"error":"Child not found"}`.
- `POST /api/triage/resolve` with mismatched amounts returns `{"status":422,...}`.
- `POST /api/auth/login` with wrong password returns `{"status":401,...}`.
- `POST /api/children` with missing required fields returns `{"status":400,"errors":[...]}`.
- `GET /api/dashboard` without Authorization header returns `{"status":401,...}` (JSON, not HTML).
- A simulated unhandled exception returns `{"status":500,"error":"Internal server error"}`.
- The M-Pesa webhook `POST /api/mpesa/c2b/confirm` NEVER returns a 4xx or 5xx to Safaricom —
  exceptions inside the handler are caught internally and always respond `200`.
