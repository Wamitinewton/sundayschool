package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.request.ManualAllocationRequest;
import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.dto.response.TriagePaymentResponse;
import com.newton.sundayschool.exception.AllocationException;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.repository.ChildRepository;
import com.newton.sundayschool.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TriageServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private AllocationService allocationService;
    @Mock private ChildRepository childRepository;
    @Mock private SmsService smsService;
    @Mock private PaymentService paymentService;

    @InjectMocks
    private TriageService triageService;

    @Test
    void listUnallocated_returnsMappedResponses() {
        Payment p = unallocatedPayment();
        when(paymentRepository.findByStatusOrderByReceivedAtAsc(Payment.Status.UNALLOCATED))
                .thenReturn(List.of(p));

        List<TriagePaymentResponse> result = triageService.listUnallocated();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getMpesaRef()).isEqualTo("TXN001");
        assertThat(result.get(0).getFlagReason()).isEqualTo(FlagReason.UNKNOWN_PHONE);
    }

    @Test
    void resolve_happyPath_callsResolveManuallyAndReturnResponse() {
        UUID paymentId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        Payment payment = unallocatedPayment();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(childRepository.existsById(childId)).thenReturn(true);
        when(paymentService.getPaymentWithAllocations(payment.getId()))
                .thenReturn(AllocationResponse.builder()
                        .paymentId(payment.getId())
                        .mpesaRef("TXN001")
                        .totalAmount(payment.getAmount())
                        .allocations(List.of())
                        .build());

        ManualAllocationRequest req = buildRequest(paymentId, childId, new BigDecimal("500.00"));
        AllocationResponse result = triageService.resolve(req);

        assertThat(result.getMpesaRef()).isEqualTo("TXN001");
        verify(allocationService).resolveManually(eq(payment), any());
        verify(smsService).sendAllocationSms(any(), any(), any());
    }

    @Test
    void resolve_paymentNotFound_throwsResourceNotFound() {
        UUID paymentId = UUID.randomUUID();
        when(paymentRepository.findById(paymentId)).thenReturn(Optional.empty());

        ManualAllocationRequest req = buildRequest(paymentId, UUID.randomUUID(), new BigDecimal("500.00"));

        assertThatThrownBy(() -> triageService.resolve(req))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void resolve_paymentAlreadyAllocated_throwsAllocationException() {
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .mpesaRef("TXN001")
                .phoneNumber("254712345678")
                .amount(new BigDecimal("500.00"))
                .status(Payment.Status.ALLOCATED)
                .receivedAt(OffsetDateTime.now())
                .source(Payment.Source.C2B)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));

        ManualAllocationRequest req = buildRequest(paymentId, UUID.randomUUID(), new BigDecimal("500.00"));

        assertThatThrownBy(() -> triageService.resolve(req))
                .isInstanceOf(AllocationException.class)
                .hasMessageContaining("UNALLOCATED");
    }

    @Test
    void resolve_amountMismatch_throwsAllocationException() {
        UUID paymentId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        Payment payment = unallocatedPayment();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(childRepository.existsById(childId)).thenReturn(true);

        ManualAllocationRequest req = buildRequest(paymentId, childId, new BigDecimal("300.00"));

        assertThatThrownBy(() -> triageService.resolve(req))
                .isInstanceOf(AllocationException.class)
                .hasMessageContaining("does not match");
    }

    @Test
    void resolve_childNotFound_throwsResourceNotFound() {
        UUID paymentId = UUID.randomUUID();
        UUID childId = UUID.randomUUID();
        Payment payment = unallocatedPayment();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(childRepository.existsById(childId)).thenReturn(false);

        ManualAllocationRequest req = buildRequest(paymentId, childId, new BigDecimal("500.00"));

        assertThatThrownBy(() -> triageService.resolve(req))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Child not found");
    }

    private Payment unallocatedPayment() {
        return Payment.builder()
                .id(UUID.randomUUID())
                .mpesaRef("TXN001")
                .phoneNumber("254712345678")
                .amount(new BigDecimal("500.00"))
                .status(Payment.Status.UNALLOCATED)
                .flagReason(FlagReason.UNKNOWN_PHONE)
                .receivedAt(OffsetDateTime.now())
                .source(Payment.Source.C2B)
                .build();
    }

    private ManualAllocationRequest buildRequest(UUID paymentId, UUID childId, BigDecimal amount) {
        ManualAllocationRequest req = new ManualAllocationRequest();
        req.setPaymentId(paymentId);
        ManualAllocationRequest.AllocationItem item = new ManualAllocationRequest.AllocationItem();
        item.setChildId(childId);
        item.setAmount(amount);
        req.setAllocations(List.of(item));
        return req;
    }
}
