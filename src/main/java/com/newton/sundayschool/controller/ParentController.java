package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.dto.response.ParentResponse;
import com.newton.sundayschool.service.ParentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
