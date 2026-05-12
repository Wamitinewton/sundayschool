package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.*;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.model.SpecialFund;
import com.newton.sundayschool.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ReportService {

    private final AllocationRepository allocationRepository;
    private final ExpenseRepository expenseRepository;
    private final SpecialFundRepository specialFundRepository;
    private final ChildRepository childRepository;
    private final ParentRepository parentRepository;
    private final PaymentRepository paymentRepository;

    @Transactional(readOnly = true)
    public SummaryReportResponse getSummary() {
        BigDecimal totalContributions = allocationRepository.totalGeneralContributions();
        BigDecimal totalExpenses = expenseRepository.sumAllExpenses();
        BigDecimal birthdayBalance = specialFundRepository.findByName("BIRTHDAY")
                .map(SpecialFund::getBalance)
                .orElse(BigDecimal.ZERO);

        return SummaryReportResponse.builder()
                .totalContributions(totalContributions)
                .totalExpenses(totalExpenses)
                .netBalance(totalContributions.subtract(totalExpenses))
                .birthdayFundBalance(birthdayBalance)
                .period(SummaryReportResponse.Period.builder()
                        .from(LocalDate.of(2000, 1, 1))
                        .to(LocalDate.now())
                        .build())
                .build();
    }

    @Transactional(readOnly = true)
    public MonthlyReportResponse getMonthly(int year) {
        List<Object[]> contribRows = allocationRepository.monthlyContributions(year);
        List<Object[]> expenseRows = expenseRepository.monthlyExpenses(year);

        Map<String, BigDecimal> contribMap = new LinkedHashMap<>();
        for (Object[] row : contribRows) {
            String month = row[0].toString().substring(0, 7);
            contribMap.put(month, BigDecimal.valueOf(((Number) row[1]).doubleValue()));
        }

        Map<String, BigDecimal> expenseMap = new HashMap<>();
        for (Object[] row : expenseRows) {
            String month = row[0].toString().substring(0, 7);
            expenseMap.put(month, BigDecimal.valueOf(((Number) row[1]).doubleValue()));
        }

        Set<String> allMonths = new LinkedHashSet<>();
        allMonths.addAll(contribMap.keySet());
        allMonths.addAll(expenseMap.keySet());

        List<MonthlyReportResponse.MonthEntry> months = allMonths.stream()
                .map(month -> {
                    BigDecimal contrib = contribMap.getOrDefault(month, BigDecimal.ZERO);
                    BigDecimal expense = expenseMap.getOrDefault(month, BigDecimal.ZERO);
                    return MonthlyReportResponse.MonthEntry.builder()
                            .month(month)
                            .contributions(contrib)
                            .expenses(expense)
                            .net(contrib.subtract(expense))
                            .build();
                })
                .sorted(Comparator.comparing(MonthlyReportResponse.MonthEntry::getMonth).reversed())
                .collect(Collectors.toList());

        return MonthlyReportResponse.builder().year(year).months(months).build();
    }

    @Transactional(readOnly = true)
    public ChildReportResponse getChildReport(UUID childId) {
        var child = childRepository.findById(childId)
                .orElseThrow(() -> new ResourceNotFoundException("Child not found"));
        var allocations = allocationRepository.findByChildIdOrderByCreatedAtDesc(childId);
        BigDecimal total = allocationRepository.sumByChildId(childId);

        var entries = allocations.stream()
                .map(a -> ChildReportResponse.AllocationEntry.builder()
                        .allocationId(a.getId())
                        .amount(a.getAmountAllocated())
                        .allocatedBy(a.getAllocatedBy())
                        .createdAt(a.getCreatedAt())
                        .mpesaRef(a.getPayment().getMpesaRef())
                        .build())
                .collect(Collectors.toList());

        return ChildReportResponse.builder()
                .childId(child.getId())
                .childName(child.getFirstName() + " " + child.getLastName())
                .totalAllocated(total)
                .allocations(entries)
                .build();
    }

    @Transactional(readOnly = true)
    public ParentReportResponse getParentReport(UUID parentId) {
        var parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new ResourceNotFoundException("Parent not found"));
        var payments = paymentRepository.findByParentIdOrderByReceivedAtDesc(parentId);
        BigDecimal total = payments.stream()
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        var entries = payments.stream()
                .map(p -> ParentReportResponse.PaymentEntry.builder()
                        .paymentId(p.getId())
                        .mpesaRef(p.getMpesaRef())
                        .amount(p.getAmount())
                        .status(p.getStatus().name())
                        .receivedAt(p.getReceivedAt())
                        .build())
                .collect(Collectors.toList());

        return ParentReportResponse.builder()
                .parentId(parent.getId())
                .parentName(parent.getName())
                .phoneNumber(parent.getPhoneNumber())
                .totalPaid(total)
                .payments(entries)
                .build();
    }
}
