package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.AllocationResponse;
import com.newton.sundayschool.dto.response.PageResponse;
import com.newton.sundayschool.dto.response.PaymentResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Allocation;
import com.newton.sundayschool.model.Child;
import com.newton.sundayschool.model.Parent;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.repository.AllocationRepository;
import com.newton.sundayschool.repository.PaymentRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private AllocationRepository allocationRepository;

    @InjectMocks
    private PaymentService paymentService;

    @Test
    void listPayments_returnsPagedResponse() {
        Payment payment = allocatedPayment();
        when(paymentRepository.findFiltered(any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(payment)));

        PageResponse<PaymentResponse> result = paymentService.listPayments(
                null, null, null, null, 0, 20);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).getMpesaRef()).isEqualTo("TXN001");
    }

    @Test
    void listPayments_withStatusFilter_passesStatusToRepository() {
        when(paymentRepository.findFiltered(
                eq(Payment.Status.ALLOCATED), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        PageResponse<PaymentResponse> result = paymentService.listPayments(
                Payment.Status.ALLOCATED, null, null, null, 0, 20);

        assertThat(result.getContent()).isEmpty();
    }

    @Test
    void getPaymentWithAllocations_withKnownId_returnsAllocationResponse() {
        UUID id = UUID.randomUUID();
        Payment payment = allocatedPayment();
        Allocation alloc = allocation(payment);

        when(paymentRepository.findById(id)).thenReturn(Optional.of(payment));
        when(allocationRepository.findByPaymentId(id)).thenReturn(List.of(alloc));

        AllocationResponse result = paymentService.getPaymentWithAllocations(id);

        assertThat(result.getMpesaRef()).isEqualTo("TXN001");
        assertThat(result.getAllocations()).hasSize(1);
        assertThat(result.getAllocations().get(0).getAllocatedBy()).isEqualTo("AUTO");
    }

    @Test
    void getPaymentWithAllocations_withUnknownId_throwsResourceNotFound() {
        UUID id = UUID.randomUUID();
        when(paymentRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.getPaymentWithAllocations(id))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private Payment allocatedPayment() {
        return Payment.builder()
                .id(UUID.randomUUID())
                .mpesaRef("TXN001")
                .phoneNumber("254712345678")
                .amount(new BigDecimal("500.00"))
                .source(Payment.Source.C2B)
                .status(Payment.Status.ALLOCATED)
                .receivedAt(OffsetDateTime.now())
                .build();
    }

    private Allocation allocation(Payment payment) {
        Child child = Child.builder()
                .id(UUID.randomUUID())
                .firstName("Alice")
                .lastName("Doe")
                .dateOfBirth(LocalDate.of(2015, 1, 1))
                .build();
        return Allocation.builder()
                .id(UUID.randomUUID())
                .payment(payment)
                .child(child)
                .amountAllocated(payment.getAmount())
                .allocatedBy("AUTO")
                .build();
    }
}
