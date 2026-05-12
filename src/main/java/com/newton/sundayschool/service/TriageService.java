package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.request.ManualAllocationRequest;
import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.dto.response.TriagePaymentResponse;
import com.newton.sundayschool.exception.AllocationException;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.repository.ChildRepository;
import com.newton.sundayschool.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TriageService {

    private final PaymentRepository paymentRepository;
    private final AllocationService allocationService;
    private final ChildRepository childRepository;
    private final SmsService smsService;
    private final PaymentService paymentService;

    @Transactional(readOnly = true)
    public List<TriagePaymentResponse> listUnallocated() {
        return paymentRepository
                .findByStatusOrderByReceivedAtAsc(Payment.Status.UNALLOCATED)
                .stream()
                .map(this::toTriageResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public AllocationResponse resolve(ManualAllocationRequest req) {
        Payment payment = paymentRepository.findById(req.getPaymentId())
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + req.getPaymentId()));

        if (payment.getStatus() != Payment.Status.UNALLOCATED) {
            throw new AllocationException("Payment is not in UNALLOCATED status");
        }

        for (ManualAllocationRequest.AllocationItem item : req.getAllocations()) {
            if (!childRepository.existsById(item.getChildId())) {
                throw new ResourceNotFoundException("Child not found: " + item.getChildId());
            }
        }

        BigDecimal total = req.getAllocations().stream()
                .map(ManualAllocationRequest.AllocationItem::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (payment.getAmount().subtract(total).abs().compareTo(new BigDecimal("0.01")) > 0) {
            throw new AllocationException(
                    "Allocation sum " + total + " does not match payment amount " + payment.getAmount());
        }

        List<ManualChildAllocation> allocs = req.getAllocations().stream()
                .map(a -> new ManualChildAllocation(a.getChildId(), a.getAmount()))
                .collect(Collectors.toList());

        allocationService.resolveManually(payment, allocs);

        smsService.sendAllocationSms(
                payment.getPhoneNumber(),
                payment.getAmount(),
                new AllocationOutcome.Allocated(
                        allocs.stream()
                                .map(a -> new ChildAllocation(a.childId(), a.amount()))
                                .toList()));

        return paymentService.getPaymentWithAllocations(payment.getId());
    }

    private TriagePaymentResponse toTriageResponse(Payment p) {
        return TriagePaymentResponse.builder()
                .id(p.getId())
                .mpesaRef(p.getMpesaRef())
                .phoneNumber(p.getPhoneNumber())
                .amount(p.getAmount())
                .accountReference(p.getAccountReference())
                .flagReason(p.getFlagReason())
                .source(p.getSource() != null ? p.getSource().name() : null)
                .receivedAt(p.getReceivedAt())
                .parent(p.getParent() == null ? null :
                        TriagePaymentResponse.ParentSummary.builder()
                                .id(p.getParent().getId())
                                .name(p.getParent().getName())
                                .build())
                .build();
    }
}
