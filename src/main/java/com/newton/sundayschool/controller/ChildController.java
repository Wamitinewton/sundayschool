package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.request.CreateChildRequest;
import com.newton.sundayschool.dto.request.UpdateChildRequest;
import com.newton.sundayschool.dto.response.ChildResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.service.ChildService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
