package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.request.StkPushRequest;
import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.dto.response.PaymentResponse;
import com.newton.sundayschool.dto.response.StkPushInitiateResponse;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.service.PaymentService;
import com.newton.sundayschool.service.StkPushService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final StkPushService stkPushService;

    @GetMapping
    public ResponseEntity<PageResponse<PaymentResponse>> list(
            @RequestParam(required = false) Payment.Status status,
            @RequestParam(required = false) Payment.Source source,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(paymentService.listPayments(status, source, from, to, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<AllocationResponse> get(@PathVariable UUID id) {
        return ResponseEntity.ok(paymentService.getPaymentWithAllocations(id));
    }

    @PostMapping("/stk-push")
    public ResponseEntity<StkPushInitiateResponse> stkPush(
            @Valid @RequestBody StkPushRequest req) {
        return ResponseEntity.accepted().body(stkPushService.initiate(req));
    }
}
