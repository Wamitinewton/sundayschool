package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.ChildReportResponse;
import com.newton.sundayschool.dto.response.MonthlyReportResponse;
import com.newton.sundayschool.dto.response.ParentReportResponse;
import com.newton.sundayschool.dto.response.SummaryReportResponse;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.*;
import com.newton.sundayschool.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock private AllocationRepository allocationRepository;
    @Mock private ExpenseRepository expenseRepository;
    @Mock private SpecialFundRepository specialFundRepository;
    @Mock private ChildRepository childRepository;
    @Mock private ParentRepository parentRepository;
    @Mock private PaymentRepository paymentRepository;

    @InjectMocks
    private ReportService reportService;

    @Test
    void getSummary_netBalance_equalsContributionsMinusExpenses() {
        when(allocationRepository.totalGeneralContributions()).thenReturn(new BigDecimal("10000.00"));
        when(expenseRepository.sumAllExpenses()).thenReturn(new BigDecimal("3000.00"));
        when(specialFundRepository.findByName("BIRTHDAY")).thenReturn(Optional.empty());

        SummaryReportResponse response = reportService.getSummary();

        assertThat(response.getTotalContributions()).isEqualByComparingTo("10000.00");
        assertThat(response.getTotalExpenses()).isEqualByComparingTo("3000.00");
        assertThat(response.getNetBalance()).isEqualByComparingTo("7000.00");
    }

    @Test
    void getSummary_withBirthdayFund_includesFundBalance() {
        when(allocationRepository.totalGeneralContributions()).thenReturn(BigDecimal.ZERO);
        when(expenseRepository.sumAllExpenses()).thenReturn(BigDecimal.ZERO);
        SpecialFund fund = SpecialFund.builder()
                .id(UUID.randomUUID())
                .name("BIRTHDAY")
                .balance(new BigDecimal("800.00"))
                .build();
        when(specialFundRepository.findByName("BIRTHDAY")).thenReturn(Optional.of(fund));

        SummaryReportResponse response = reportService.getSummary();

        assertThat(response.getBirthdayFundBalance()).isEqualByComparingTo("800.00");
    }

    @Test
    void getMonthly_withContribAndExpenseRows_groupsByMonth() {
        List<Object[]> contribRows = new java.util.ArrayList<>();
        contribRows.add(new Object[]{"2025-03-01 00:00:00", 5000.0});
        List<Object[]> expenseRows = new java.util.ArrayList<>();
        expenseRows.add(new Object[]{"2025-03-01 00:00:00", 1200.0});
        when(allocationRepository.monthlyContributions(2025)).thenReturn(contribRows);
        when(expenseRepository.monthlyExpenses(2025)).thenReturn(expenseRows);

        MonthlyReportResponse response = reportService.getMonthly(2025);

        assertThat(response.getYear()).isEqualTo(2025);
        assertThat(response.getMonths()).hasSize(1);
        MonthlyReportResponse.MonthEntry entry = response.getMonths().get(0);
        assertThat(entry.getMonth()).isEqualTo("2025-03");
        assertThat(entry.getContributions()).isEqualByComparingTo("5000.00");
        assertThat(entry.getExpenses()).isEqualByComparingTo("1200.00");
        assertThat(entry.getNet()).isEqualByComparingTo("3800.00");
    }

    @Test
    void getMonthly_withEmptyData_returnsEmptyMonthsList() {
        when(allocationRepository.monthlyContributions(anyInt())).thenReturn(List.of());
        when(expenseRepository.monthlyExpenses(anyInt())).thenReturn(List.of());

        MonthlyReportResponse response = reportService.getMonthly(2025);

        assertThat(response.getMonths()).isEmpty();
    }

    @Test
    void getChildReport_withExistingChild_returnsAllocationsAndTotal() {
        UUID childId = UUID.randomUUID();
        Child child = child(childId, "Grace", "Wambui");
        Payment payment = payment(UUID.randomUUID(), "TXN001");
        Allocation allocation = allocation(UUID.randomUUID(), child, payment, new BigDecimal("500.00"));

        when(childRepository.findById(childId)).thenReturn(Optional.of(child));
        when(allocationRepository.findByChildIdOrderByCreatedAtDesc(childId))
                .thenReturn(List.of(allocation));
        when(allocationRepository.sumByChildId(childId)).thenReturn(new BigDecimal("500.00"));

        ChildReportResponse response = reportService.getChildReport(childId);

        assertThat(response.getChildId()).isEqualTo(childId);
        assertThat(response.getChildName()).isEqualTo("Grace Wambui");
        assertThat(response.getTotalAllocated()).isEqualByComparingTo("500.00");
        assertThat(response.getAllocations()).hasSize(1);
        assertThat(response.getAllocations().get(0).getMpesaRef()).isEqualTo("TXN001");
    }

    @Test
    void getChildReport_withUnknownChild_throwsResourceNotFoundException() {
        UUID childId = UUID.randomUUID();
        when(childRepository.findById(childId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reportService.getChildReport(childId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Child not found");
    }

    @Test
    void getParentReport_withExistingParent_returnsPaymentsAndTotal() {
        UUID parentId = UUID.randomUUID();
        Parent parent = parent(parentId, "Joyce Muthoni", "254712000001");
        Payment p1 = payment(UUID.randomUUID(), "TXN001");
        p1.setParent(parent);
        Payment p2 = payment(UUID.randomUUID(), "TXN002");
        p2.setParent(parent);

        when(parentRepository.findById(parentId)).thenReturn(Optional.of(parent));
        when(paymentRepository.findByParentIdOrderByReceivedAtDesc(parentId))
                .thenReturn(List.of(p1, p2));

        ParentReportResponse response = reportService.getParentReport(parentId);

        assertThat(response.getParentId()).isEqualTo(parentId);
        assertThat(response.getParentName()).isEqualTo("Joyce Muthoni");
        assertThat(response.getTotalPaid()).isEqualByComparingTo("1000.00");
        assertThat(response.getPayments()).hasSize(2);
    }

    @Test
    void getParentReport_withUnknownParent_throwsResourceNotFoundException() {
        UUID parentId = UUID.randomUUID();
        when(parentRepository.findById(parentId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reportService.getParentReport(parentId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Parent not found");
    }

    private Child child(UUID id, String first, String last) {
        return Child.builder()
                .id(id)
                .firstName(first)
                .lastName(last)
                .dateOfBirth(LocalDate.of(2015, 3, 10))
                .build();
    }

    private Parent parent(UUID id, String name, String phone) {
        return Parent.builder()
                .id(id)
                .name(name)
                .phoneNumber(phone)
                .build();
    }

    private Payment payment(UUID id, String mpesaRef) {
        return Payment.builder()
                .id(id)
                .phoneNumber("254712345678")
                .amount(new BigDecimal("500.00"))
                .mpesaRef(mpesaRef)
                .source(Payment.Source.C2B)
                .status(Payment.Status.ALLOCATED)
                .receivedAt(OffsetDateTime.now())
                .build();
    }

    private Allocation allocation(UUID id, Child child, Payment payment, BigDecimal amount) {
        return Allocation.builder()
                .id(id)
                .child(child)
                .payment(payment)
                .amountAllocated(amount)
                .allocatedBy("AUTO")
                .createdAt(OffsetDateTime.now())
                .build();
    }
}
