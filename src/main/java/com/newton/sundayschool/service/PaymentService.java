package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.dto.response.PaymentResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Allocation;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.repository.AllocationRepository;
import com.newton.sundayschool.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final AllocationRepository allocationRepository;

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> listPayments(
            Payment.Status status, Payment.Source source,
            LocalDate from, LocalDate to, int page, int size) {

        OffsetDateTime fromDt = from != null ? from.atStartOfDay().atOffset(ZoneOffset.UTC) : null;
        OffsetDateTime toDt   = to   != null ? to.atTime(LocalTime.MAX).atOffset(ZoneOffset.UTC) : null;

        Pageable pageable = PageRequest.of(page, size, Sort.by("receivedAt").descending());
        Page<Payment> payments = paymentRepository.findFiltered(status, source, fromDt, toDt, pageable);

        return PageResponse.<PaymentResponse>builder()
                .content(payments.getContent().stream().map(this::toResponse).collect(Collectors.toList()))
                .totalElements(payments.getTotalElements())
                .totalPages(payments.getTotalPages())
                .page(payments.getNumber())
                .size(payments.getSize())
                .build();
    }

    @Transactional(readOnly = true)
    public AllocationResponse getPaymentWithAllocations(UUID id) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + id));
        List<Allocation> allocs = allocationRepository.findByPaymentId(id);
        return AllocationResponse.builder()
                .paymentId(payment.getId())
                .mpesaRef(payment.getMpesaRef())
                .totalAmount(payment.getAmount())
                .allocations(allocs.stream().map(a -> AllocationResponse.AllocationItem.builder()
                        .id(a.getId())
                        .child(a.getChild() == null ? null :
                                AllocationResponse.ChildSummary.builder()
                                        .id(a.getChild().getId())
                                        .firstName(a.getChild().getFirstName())
                                        .lastName(a.getChild().getLastName())
                                        .build())
                        .amountAllocated(a.getAmountAllocated())
                        .allocatedBy(a.getAllocatedBy())
                        .createdAt(a.getCreatedAt())
                        .build()).collect(Collectors.toList()))
                .build();
    }

    PaymentResponse toResponse(Payment p) {
        return PaymentResponse.builder()
                .id(p.getId())
                .mpesaRef(p.getMpesaRef())
                .phoneNumber(p.getPhoneNumber())
                .amount(p.getAmount())
                .accountReference(p.getAccountReference())
                .source(p.getSource() != null ? p.getSource().name() : null)
                .status(p.getStatus() != null ? p.getStatus().name() : null)
                .flagReason(p.getFlagReason())
                .parent(p.getParent() == null ? null :
                        PaymentResponse.ParentSummary.builder()
                                .id(p.getParent().getId())
                                .name(p.getParent().getName())
                                .build())
                .receivedAt(p.getReceivedAt())
                .build();
    }
}
