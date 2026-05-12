package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/allocations")
@RequiredArgsConstructor
public class AllocationController {

    private final PaymentService paymentService;

    @GetMapping("/payment/{paymentId}")
    public ResponseEntity<AllocationResponse> byPayment(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(paymentService.getPaymentWithAllocations(paymentId));
    }
}
