package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.DashboardResponse;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.model.SpecialFund;
import com.newton.sundayschool.repository.AllocationRepository;
import com.newton.sundayschool.repository.ExpenseRepository;
import com.newton.sundayschool.repository.PaymentRepository;
import com.newton.sundayschool.repository.SpecialFundRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock private AllocationRepository allocationRepository;
    @Mock private SpecialFundRepository specialFundRepository;
    @Mock private PaymentRepository paymentRepository;
    @Mock private ExpenseRepository expenseRepository;

    @InjectMocks
    private DashboardService dashboardService;

    @Test
    void getDashboard_withNoPayments_returnsZeroAggregates() {
        when(allocationRepository.totalGeneralContributions()).thenReturn(BigDecimal.ZERO);
        when(specialFundRepository.findByName("BIRTHDAY")).thenReturn(Optional.empty());
        when(paymentRepository.countByStatus(Payment.Status.UNALLOCATED)).thenReturn(0L);
        when(paymentRepository.findTop10ByStatusOrderByReceivedAtDesc(Payment.Status.ALLOCATED))
                .thenReturn(List.of());
        when(paymentRepository.findTop5ByStatusOrderByReceivedAtDesc(Payment.Status.UNALLOCATED))
                .thenReturn(List.of());

        DashboardResponse response = dashboardService.getDashboard();

        assertThat(response.getTotalGeneralContributions()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.getBirthdayFundBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(response.getPendingTriageCount()).isZero();
        assertThat(response.getRecentActivity()).isEmpty();
    }

    @Test
    void getDashboard_withBirthdayFund_returnsFundBalance() {
        SpecialFund fund = SpecialFund.builder()
                .id(UUID.randomUUID())
                .name("BIRTHDAY")
                .balance(new BigDecimal("2500.00"))
                .build();
        when(allocationRepository.totalGeneralContributions()).thenReturn(BigDecimal.ZERO);
        when(specialFundRepository.findByName("BIRTHDAY")).thenReturn(Optional.of(fund));
        when(paymentRepository.countByStatus(Payment.Status.UNALLOCATED)).thenReturn(0L);
        when(paymentRepository.findTop10ByStatusOrderByReceivedAtDesc(Payment.Status.ALLOCATED))
                .thenReturn(List.of());
        when(paymentRepository.findTop5ByStatusOrderByReceivedAtDesc(Payment.Status.UNALLOCATED))
                .thenReturn(List.of());

        DashboardResponse response = dashboardService.getDashboard();

        assertThat(response.getBirthdayFundBalance()).isEqualByComparingTo("2500.00");
    }

    @Test
    void getDashboard_withMixedActivity_capsListAtTen() {
        when(allocationRepository.totalGeneralContributions()).thenReturn(new BigDecimal("5000.00"));
        when(specialFundRepository.findByName("BIRTHDAY")).thenReturn(Optional.empty());
        when(paymentRepository.countByStatus(Payment.Status.UNALLOCATED)).thenReturn(2L);
        when(paymentRepository.findTop10ByStatusOrderByReceivedAtDesc(Payment.Status.ALLOCATED))
                .thenReturn(allocatedPayments(8));
        when(paymentRepository.findTop5ByStatusOrderByReceivedAtDesc(Payment.Status.UNALLOCATED))
                .thenReturn(allocatedPayments(5));

        DashboardResponse response = dashboardService.getDashboard();

        assertThat(response.getRecentActivity()).hasSize(10);
    }

    @Test
    void getDashboard_pendingTriageCount_reflectsRepositoryValue() {
        when(allocationRepository.totalGeneralContributions()).thenReturn(BigDecimal.ZERO);
        when(specialFundRepository.findByName("BIRTHDAY")).thenReturn(Optional.empty());
        when(paymentRepository.countByStatus(Payment.Status.UNALLOCATED)).thenReturn(7L);
        when(paymentRepository.findTop10ByStatusOrderByReceivedAtDesc(Payment.Status.ALLOCATED))
                .thenReturn(List.of());
        when(paymentRepository.findTop5ByStatusOrderByReceivedAtDesc(Payment.Status.UNALLOCATED))
                .thenReturn(List.of());

        DashboardResponse response = dashboardService.getDashboard();

        assertThat(response.getPendingTriageCount()).isEqualTo(7L);
    }

    private List<Payment> allocatedPayments(int count) {
        List<Payment> payments = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            payments.add(Payment.builder()
                    .id(UUID.randomUUID())
                    .phoneNumber("254712345678")
                    .amount(new BigDecimal("100.00"))
                    .mpesaRef("TXN" + i)
                    .source(Payment.Source.C2B)
                    .status(Payment.Status.ALLOCATED)
                    .receivedAt(OffsetDateTime.now().minusMinutes(i))
                    .build());
        }
        return payments;
    }
}
