package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.request.ManualAllocationRequest;
import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.dto.response.TriagePaymentResponse;
import com.newton.sundayschool.service.TriageService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/triage")
@RequiredArgsConstructor
public class TriageController {

    private final TriageService triageService;

    @GetMapping
    public ResponseEntity<List<TriagePaymentResponse>> list() {
        return ResponseEntity.ok(triageService.listUnallocated());
    }

    @PostMapping("/resolve")
    public ResponseEntity<AllocationResponse> resolve(
            @Valid @RequestBody ManualAllocationRequest req) {
        return ResponseEntity.ok(triageService.resolve(req));
    }
}
