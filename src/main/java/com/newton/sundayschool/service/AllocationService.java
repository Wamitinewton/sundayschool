package com.newton.sundayschool.service;

import com.newton.sundayschool.model.*;
import com.newton.sundayschool.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class AllocationService {

    private final AllocationEngine allocationEngine;
    private final PaymentRepository paymentRepository;
    private final AllocationRepository allocationRepository;
    private final ChildRepository childRepository;
    private final ParentRepository parentRepository;
    private final SpecialFundRepository specialFundRepository;
    private final SpecialFundTransactionRepository specialFundTransactionRepository;

    @Transactional
    public AllocationOutcome processAllocation(Payment payment) {
        payment = paymentRepository.save(payment);

        AllocationOutcome outcome = allocationEngine.decide(
                payment.getPhoneNumber(),
                payment.getAmount(),
                payment.getAccountReference());

        if (outcome instanceof AllocationOutcome.Allocated allocated) {
            persistChildAllocations(payment, allocated.childAllocations(), "AUTO");
            linkParentToPayment(payment);
            payment.setStatus(Payment.Status.ALLOCATED);
        } else if (outcome instanceof AllocationOutcome.AllocatedBirthday birthday) {
            persistBirthdayAllocation(payment, birthday.amount());
            linkParentToPayment(payment);
            payment.setStatus(Payment.Status.ALLOCATED);
        } else if (outcome instanceof AllocationOutcome.Unallocated unallocated) {
            payment.setFlagReason(unallocated.flagReason());
            payment.setStatus(Payment.Status.UNALLOCATED);
            if (FlagReason.UNKNOWN_PHONE.equals(unallocated.flagReason())) {
                String phone = payment.getPhoneNumber();
                Parent ghost = parentRepository.findByPhoneNumber(phone)
                        .orElseGet(() -> parentRepository.save(
                                Parent.builder().phoneNumber(phone).build()));
                payment.setParent(ghost);
            }
        }

        paymentRepository.save(payment);
        log.info("Payment {} → {}", payment.getMpesaRef(), payment.getStatus());
        return outcome;
    }

    @Transactional
    public void resolveManually(Payment payment, List<ManualChildAllocation> allocations) {
        persistChildAllocations(payment,
                allocations.stream()
                        .map(a -> new ChildAllocation(a.childId(), a.amount()))
                        .toList(),
                "ADMIN");
        payment.setStatus(Payment.Status.ALLOCATED);
        payment.setFlagReason(null);
        paymentRepository.save(payment);
    }

    private void persistChildAllocations(Payment payment,
                                          List<ChildAllocation> childAllocations,
                                          String allocatedBy) {
        for (ChildAllocation ca : childAllocations) {
            Child child = childRepository.findById(ca.childId())
                    .orElseThrow(() -> new IllegalArgumentException("Child not found: " + ca.childId()));
            Allocation alloc = Allocation.builder()
                    .payment(payment)
                    .child(child)
                    .amountAllocated(ca.amount())
                    .allocatedBy(allocatedBy)
                    .build();
            allocationRepository.save(alloc);
        }
    }

    private void persistBirthdayAllocation(Payment payment, java.math.BigDecimal amount) {
        SpecialFund fund = specialFundRepository.findByName("BIRTHDAY")
                .orElseThrow(() -> new IllegalStateException("BIRTHDAY fund not found"));
        fund.setBalance(fund.getBalance().add(amount));
        specialFundRepository.save(fund);
        SpecialFundTransaction tx = SpecialFundTransaction.builder()
                .fund(fund)
                .payment(payment)
                .amount(amount)
                .direction("IN")
                .description("M-Pesa contribution routed to birthday fund")
                .build();
        specialFundTransactionRepository.save(tx);
    }

    private void linkParentToPayment(Payment payment) {
        if (payment.getParent() == null) {
            parentRepository.findByPhoneNumber(payment.getPhoneNumber())
                    .ifPresent(payment::setParent);
        }
    }
}
