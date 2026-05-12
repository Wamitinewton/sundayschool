# WF-06 — Children & Parents API

## Goal
Implement the full Children and Parents CRUD REST API. Children registration auto-creates or
links a parent by phone number. The parent's phone is the global linking key.

## Prerequisites
- WF-05 (Spring Security in place — all new endpoints are protected by JWT)
- WF-03 (`Child`, `Parent` entities)
- WF-04 (`ChildRepository`, `ParentRepository`)

---

## Step 1 — `PhoneNormalizer.java`

All phone numbers entering the system (from admin input or M-Pesa callbacks) are normalised
to `254XXXXXXXXX` format before any DB operation.

```java
package com.newton.sundayschool.util;

import org.springframework.stereotype.Component;

@Component
public class PhoneNormalizer {

    public String normalise(String raw) {
        if (raw == null) return null;
        String digits = raw.replaceAll("[^\\d]", "");
        if (digits.startsWith("254") && digits.length() == 12) return digits;
        if (digits.startsWith("0") && digits.length() == 10) return "254" + digits.substring(1);
        if (digits.length() == 9) return "254" + digits;
        return digits;
    }
}
```

---

## Step 2 — `DateUtil.java`

Utility for age calculation and birthday helpers.

```java
package com.newton.sundayschool.util;

import org.springframework.stereotype.Component;
import java.time.LocalDate;
import java.time.Period;

@Component
public class DateUtil {

    public int calculateAge(LocalDate dateOfBirth) {
        return Period.between(dateOfBirth, LocalDate.now()).getYears();
    }

    public long daysUntilNextBirthday(LocalDate dateOfBirth) {
        LocalDate today = LocalDate.now();
        LocalDate nextBirthday = dateOfBirth.withYear(today.getYear());
        if (!nextBirthday.isAfter(today)) {
            nextBirthday = nextBirthday.plusYears(1);
        }
        return today.until(nextBirthday, java.time.temporal.ChronoUnit.DAYS);
    }
}
```

---

## Step 3 — DTOs

### `CreateChildRequest.java`
```java
package com.newton.sundayschool.dto.request;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.time.LocalDate;

@Data
public class CreateChildRequest {
    @NotBlank
    private String firstName;
    @NotBlank
    private String lastName;
    @NotNull @Past
    private LocalDate dateOfBirth;
    @NotBlank
    private String parentName;
    @NotBlank
    private String parentPhone;
}
```

### `UpdateChildRequest.java`
```java
package com.newton.sundayschool.dto.request;

import lombok.Data;
import java.time.LocalDate;
import java.util.UUID;

@Data
public class UpdateChildRequest {
    private String firstName;
    private String lastName;
    private LocalDate dateOfBirth;
    private UUID parentId;
}
```

### `ChildResponse.java`
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.time.LocalDate;
import java.util.UUID;

@Data @Builder
public class ChildResponse {
    private UUID id;
    private String firstName;
    private String lastName;
    private LocalDate dateOfBirth;
    private int age;
    private ParentSummary parent;

    @Data @Builder
    public static class ParentSummary {
        private UUID id;
        private String name;
        private String phoneNumber;
    }
}
```

### `ParentResponse.java`
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data @Builder
public class ParentResponse {
    private UUID id;
    private String name;
    private String phoneNumber;
    private List<ChildSummary> children;
    private BigDecimal totalContributions;
    private OffsetDateTime createdAt;

    @Data @Builder
    public static class ChildSummary {
        private UUID id;
        private String firstName;
        private String lastName;
    }
}
```

### `PageResponse.java` (generic wrapper — reused across all paginated endpoints)
```java
package com.newton.sundayschool.dto.response;

import lombok.*;
import java.util.List;

@Data @Builder
@AllArgsConstructor
@NoArgsConstructor
public class PageResponse<T> {
    private List<T> content;
    private long totalElements;
    private int totalPages;
    private int page;
    private int size;
}
```

---

## Step 4 — `ParentService.java`

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.dto.response.ParentResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Parent;
import com.newton.sundayschool.repository.AllocationRepository;
import com.newton.sundayschool.repository.ParentRepository;
import com.newton.sundayschool.util.PhoneNormalizer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ParentService {

    private final ParentRepository parentRepository;
    private final AllocationRepository allocationRepository;
    private final PhoneNormalizer phoneNormalizer;

    @Transactional(readOnly = true)
    public PageResponse<ParentResponse> listParents(String search, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by("name").ascending());
        Page<Parent> parents = (search != null && !search.isBlank())
                ? parentRepository.searchParents(search, pageable)
                : parentRepository.findAll(pageable);
        return toPageResponse(parents);
    }

    @Transactional(readOnly = true)
    public ParentResponse getParent(UUID id) {
        Parent parent = parentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Parent not found"));
        return toResponse(parent, true);
    }

    @Transactional
    public ParentResponse updateParent(UUID id, String name, String phone) {
        Parent parent = parentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Parent not found"));
        if (name != null && !name.isBlank()) parent.setName(name);
        if (phone != null && !phone.isBlank()) parent.setPhoneNumber(phoneNormalizer.normalise(phone));
        return toResponse(parentRepository.save(parent), false);
    }

    // Used by ChildService and AllocationEngine — finds or creates a parent by phone
    @Transactional
    public Parent findOrCreateByPhone(String rawPhone, String name) {
        String normalised = phoneNormalizer.normalise(rawPhone);
        return parentRepository.findByPhoneNumber(normalised).orElseGet(() -> {
            Parent ghost = Parent.builder()
                    .phoneNumber(normalised)
                    .name(name)
                    .build();
            return parentRepository.save(ghost);
        });
    }

    private ParentResponse toResponse(Parent parent, boolean includeChildren) {
        var builder = ParentResponse.builder()
                .id(parent.getId())
                .name(parent.getName())
                .phoneNumber(parent.getPhoneNumber())
                .createdAt(parent.getCreatedAt())
                .totalContributions(allocationRepository.sumByChildId(parent.getId()));
        if (includeChildren) {
            builder.children(parent.getChildren().stream()
                    .map(c -> ParentResponse.ChildSummary.builder()
                            .id(c.getId())
                            .firstName(c.getFirstName())
                            .lastName(c.getLastName())
                            .build())
                    .collect(Collectors.toList()));
        }
        return builder.build();
    }

    private PageResponse<ParentResponse> toPageResponse(Page<Parent> page) {
        return PageResponse.<ParentResponse>builder()
                .content(page.getContent().stream()
                        .map(p -> toResponse(p, false))
                        .collect(Collectors.toList()))
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .page(page.getNumber())
                .size(page.getSize())
                .build();
    }
}
```

---

## Step 5 — `ChildService.java`

```java
package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.request.CreateChildRequest;
import com.newton.sundayschool.dto.request.UpdateChildRequest;
import com.newton.sundayschool.dto.response.ChildResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Child;
import com.newton.sundayschool.repository.ChildRepository;
import com.newton.sundayschool.repository.ParentRepository;
import com.newton.sundayschool.util.DateUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ChildService {

    private final ChildRepository childRepository;
    private final ParentRepository parentRepository;
    private final ParentService parentService;
    private final DateUtil dateUtil;

    @Transactional(readOnly = true)
    public PageResponse<ChildResponse> listChildren(String search, int page, int size, String sort) {
        Sort sortBy = Sort.by(sort != null ? sort : "firstName").ascending();
        Pageable pageable = PageRequest.of(page, size, sortBy);
        Page<Child> children = (search != null && !search.isBlank())
                ? childRepository.searchChildren(search, pageable)
                : childRepository.findAll(pageable);
        return toPageResponse(children);
    }

    @Transactional(readOnly = true)
    public ChildResponse getChild(UUID id) {
        return toResponse(childRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Child not found")));
    }

    @Transactional
    public ChildResponse createChild(CreateChildRequest req) {
        var parent = parentService.findOrCreateByPhone(req.getParentPhone(), req.getParentName());
        // If parent already exists but name is missing, fill it in
        if (parent.getName() == null && req.getParentName() != null) {
            parent.setName(req.getParentName());
            parentRepository.save(parent);
        }
        Child child = Child.builder()
                .firstName(req.getFirstName())
                .lastName(req.getLastName())
                .dateOfBirth(req.getDateOfBirth())
                .parent(parent)
                .build();
        return toResponse(childRepository.save(child));
    }

    @Transactional
    public ChildResponse updateChild(UUID id, UpdateChildRequest req) {
        Child child = childRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Child not found"));
        if (req.getFirstName() != null) child.setFirstName(req.getFirstName());
        if (req.getLastName() != null) child.setLastName(req.getLastName());
        if (req.getDateOfBirth() != null) child.setDateOfBirth(req.getDateOfBirth());
        if (req.getParentId() != null) {
            var parent = parentRepository.findById(req.getParentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent not found"));
            child.setParent(parent);
        }
        return toResponse(childRepository.save(child));
    }

    @Transactional
    public void deleteChild(UUID id) {
        if (!childRepository.existsById(id)) throw new ResourceNotFoundException("Child not found");
        childRepository.deleteById(id);
    }

    ChildResponse toResponse(Child child) {
        var parentSummary = child.getParent() == null ? null :
                ChildResponse.ParentSummary.builder()
                        .id(child.getParent().getId())
                        .name(child.getParent().getName())
                        .phoneNumber(child.getParent().getPhoneNumber())
                        .build();
        return ChildResponse.builder()
                .id(child.getId())
                .firstName(child.getFirstName())
                .lastName(child.getLastName())
                .dateOfBirth(child.getDateOfBirth())
                .age(dateUtil.calculateAge(child.getDateOfBirth()))
                .parent(parentSummary)
                .build();
    }

    private PageResponse<ChildResponse> toPageResponse(Page<Child> page) {
        return PageResponse.<ChildResponse>builder()
                .content(page.getContent().stream().map(this::toResponse).collect(Collectors.toList()))
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .page(page.getNumber())
                .size(page.getSize())
                .build();
    }
}
```

---

## Step 6 — `ChildController.java`

```java
package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.request.CreateChildRequest;
import com.newton.sundayschool.dto.request.UpdateChildRequest;
import com.newton.sundayschool.dto.response.ChildResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.service.ChildService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/children")
@RequiredArgsConstructor
public class ChildController {

    private final ChildService childService;

    @GetMapping
    public ResponseEntity<PageResponse<ChildResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "firstName") String sort) {
        return ResponseEntity.ok(childService.listChildren(search, page, size, sort));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ChildResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(childService.getChild(id));
    }

    @PostMapping
    public ResponseEntity<ChildResponse> create(@Valid @RequestBody CreateChildRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(childService.createChild(req));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ChildResponse> update(
            @PathVariable UUID id, @RequestBody UpdateChildRequest req) {
        return ResponseEntity.ok(childService.updateChild(id, req));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        childService.deleteChild(id);
        return ResponseEntity.noContent().build();
    }
}
```

---

## Step 7 — `ParentController.java`

```java
package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.dto.response.ParentResponse;
import com.newton.sundayschool.service.ParentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/api/parents")
@RequiredArgsConstructor
public class ParentController {

    private final ParentService parentService;

    @GetMapping
    public ResponseEntity<PageResponse<ParentResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(parentService.listParents(search, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ParentResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(parentService.getParent(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ParentResponse> update(
            @PathVariable UUID id,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String phone) {
        return ResponseEntity.ok(parentService.updateParent(id, name, phone));
    }
}
```

---

## Acceptance Criteria

- `POST /api/children` with a new parent phone creates both a parent and child in the DB.
- `POST /api/children` with an existing parent phone links the new child to the existing parent
  (siblings share one parent row).
- `GET /api/children?search=Amara` returns matching results.
- `PUT /api/children/{id}` with partial fields updates only those fields.
- `DELETE /api/children/{id}` returns `204`. Historical `allocations` rows remain with
  `child_id` pointing to the (now gone) child — FK is ON DELETE CASCADE on allocations,
  but we should reconsider: the PROJECT.md says allocations are kept as historical records.
  Verify the FK in WF-02 is `ON DELETE CASCADE` for allocations→children, meaning allocations
  ARE deleted when child is deleted. This is acceptable — or change to `SET NULL` if history
  must be preserved. Confirm choice with team.
- Phone numbers entered as `+254712345678` or `0712345678` are stored as `254712345678`.
