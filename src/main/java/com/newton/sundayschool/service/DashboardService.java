package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.DashboardResponse;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.model.SpecialFund;
import com.newton.sundayschool.repository.AllocationRepository;
import com.newton.sundayschool.repository.ExpenseRepository;
import com.newton.sundayschool.repository.PaymentRepository;
import com.newton.sundayschool.repository.SpecialFundRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final AllocationRepository allocationRepository;
    private final SpecialFundRepository specialFundRepository;
    private final PaymentRepository paymentRepository;
    private final ExpenseRepository expenseRepository;

    @Transactional(readOnly = true)
    public DashboardResponse getDashboard() {
        BigDecimal totalContrib = allocationRepository.totalGeneralContributions();
        BigDecimal birthdayBalance = specialFundRepository.findByName("BIRTHDAY")
                .map(SpecialFund::getBalance)
                .orElse(BigDecimal.ZERO);
        long triageCount = paymentRepository.countByStatus(Payment.Status.UNALLOCATED);

        return DashboardResponse.builder()
                .totalGeneralContributions(totalContrib)
                .birthdayFundBalance(birthdayBalance)
                .pendingTriageCount(triageCount)
                .recentActivity(buildRecentActivity())
                .build();
    }

    private List<DashboardResponse.ActivityItem> buildRecentActivity() {
        List<DashboardResponse.ActivityItem> items = new ArrayList<>();

        paymentRepository.findTop10ByStatusOrderByReceivedAtDesc(Payment.Status.ALLOCATED)
                .forEach(p -> items.add(DashboardResponse.ActivityItem.builder()
                        .id(p.getId())
                        .description(buildPaymentDescription(p))
                        .timestamp(p.getReceivedAt())
                        .type("ALLOCATION")
                        .build()));

        paymentRepository.findTop5ByStatusOrderByReceivedAtDesc(Payment.Status.UNALLOCATED)
                .forEach(p -> items.add(DashboardResponse.ActivityItem.builder()
                        .id(p.getId())
                        .description("Unallocated payment flagged: KES " +
                                p.getAmount() + " from " + p.getPhoneNumber())
                        .timestamp(p.getReceivedAt())
                        .type("TRIAGE")
                        .build()));

        items.sort(Comparator.comparing(DashboardResponse.ActivityItem::getTimestamp).reversed());
        return items.subList(0, Math.min(10, items.size()));
    }

    private String buildPaymentDescription(Payment p) {
        return "KES " + p.getAmount() + " received — ref: " +
                (p.getAccountReference() != null ? p.getAccountReference() : "auto-split") +
                " from " + p.getPhoneNumber();
    }
}
