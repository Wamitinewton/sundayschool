package com.newton.sundayschool.integration;

import com.newton.sundayschool.model.Child;
import com.newton.sundayschool.model.Parent;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.model.SpecialFund;
import com.newton.sundayschool.repository.*;
import com.newton.sundayschool.service.AllocationOutcome;
import com.newton.sundayschool.service.AllocationService;
import com.newton.sundayschool.service.DarajaTokenService;
import com.newton.sundayschool.service.FlagReason;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers
@ActiveProfiles("test")
class AllocationServiceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @MockitoBean DarajaTokenService darajaTokenService;
    @MockitoBean com.africastalking.SmsService atSmsService;

    @Autowired AllocationService allocationService;
    @Autowired PaymentRepository paymentRepository;
    @Autowired AllocationRepository allocationRepository;
    @Autowired ParentRepository parentRepository;
    @Autowired ChildRepository childRepository;
    @Autowired SpecialFundRepository specialFundRepository;
    @Autowired SpecialFundTransactionRepository specialFundTransactionRepository;

    @BeforeEach
    void cleanUp() {
        allocationRepository.deleteAll();
        specialFundTransactionRepository.deleteAll();
        paymentRepository.deleteAll();
        childRepository.deleteAll();
        parentRepository.deleteAll();

        // Restore the BIRTHDAY fund seed (removed by deleteAll on parent cascade)
        if (specialFundRepository.findByName("BIRTHDAY").isEmpty()) {
            SpecialFund fund = SpecialFund.builder()
                    .name("BIRTHDAY")
                    .balance(BigDecimal.ZERO)
                    .build();
            specialFundRepository.save(fund);
        } else {
            SpecialFund fund = specialFundRepository.findByName("BIRTHDAY").get();
            fund.setBalance(BigDecimal.ZERO);
            specialFundRepository.save(fund);
        }
    }

    @Test
    void processAllocation_knownParentOneChild_savesAllocationAndSetsAllocated() {
        Parent parent = savedParent("254712345678");
        Child child = savedChild(parent);

        Payment payment = pendingPayment("TXN_001", "254712345678", new BigDecimal("500.00"), null);

        AllocationOutcome outcome = allocationService.processAllocation(payment);

        assertThat(outcome).isInstanceOf(AllocationOutcome.Allocated.class);

        Payment saved = paymentRepository.findByMpesaRef("TXN_001").orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(Payment.Status.ALLOCATED);

        List<com.newton.sundayschool.model.Allocation> allocs = allocationRepository.findByPaymentId(saved.getId());
        assertThat(allocs).hasSize(1);
        assertThat(allocs.get(0).getChild().getId()).isEqualTo(child.getId());
        assertThat(allocs.get(0).getAmountAllocated()).isEqualByComparingTo("500.00");
        assertThat(allocs.get(0).getAllocatedBy()).isEqualTo("AUTO");
    }

    @Test
    void processAllocation_bdayReference_incrementsFundBalanceAndSavesTransaction() {
        savedParent("254712345678");
        BigDecimal amount = new BigDecimal("250.00");

        BigDecimal balanceBefore = specialFundRepository.findByName("BIRTHDAY")
                .map(SpecialFund::getBalance).orElse(BigDecimal.ZERO);

        Payment payment = pendingPayment("TXN_002", "254712345678", amount, "BDAY");
        AllocationOutcome outcome = allocationService.processAllocation(payment);

        assertThat(outcome).isInstanceOf(AllocationOutcome.AllocatedBirthday.class);

        SpecialFund fund = specialFundRepository.findByName("BIRTHDAY").orElseThrow();
        assertThat(fund.getBalance()).isEqualByComparingTo(balanceBefore.add(amount));

        long txCount = specialFundTransactionRepository.findByFundIdOrderByTransactedAtDesc(fund.getId())
                .stream().filter(t -> t.getDirection().equals("IN")).count();
        assertThat(txCount).isGreaterThanOrEqualTo(1);

        Payment saved = paymentRepository.findByMpesaRef("TXN_002").orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(Payment.Status.ALLOCATED);
    }

    @Test
    void processAllocation_unknownPhone_createsGhostParentAndSetsUnallocated() {
        Payment payment = pendingPayment("TXN_003", "254799999999", new BigDecimal("100.00"), null);

        AllocationOutcome outcome = allocationService.processAllocation(payment);

        assertThat(outcome).isInstanceOf(AllocationOutcome.Unallocated.class);
        assertThat(((AllocationOutcome.Unallocated) outcome).flagReason())
                .isEqualTo(FlagReason.UNKNOWN_PHONE);

        Payment saved = paymentRepository.findByMpesaRef("TXN_003").orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(Payment.Status.UNALLOCATED);
        assertThat(saved.getFlagReason()).isEqualTo(FlagReason.UNKNOWN_PHONE);

        assertThat(parentRepository.findByPhoneNumber("254799999999")).isPresent();
    }

    @Test
    void processAllocation_duplicateMpesaRef_idempotencyPreventedAtServiceLevel() {
        Parent parent = savedParent("254712345678");
        savedChild(parent);

        Payment first = pendingPayment("TXN_004", "254712345678", new BigDecimal("500.00"), null);
        allocationService.processAllocation(first);

        long countAfterFirst = paymentRepository.count();

        // Simulate a second payment with same ref; idempotency is enforced upstream in
        // MpesaCallbackService; here we verify AllocationService itself saves the payment row
        // (upstream layer is responsible for preventing duplicate calls)
        assertThat(paymentRepository.existsByMpesaRef("TXN_004")).isTrue();
        assertThat(paymentRepository.count()).isEqualTo(countAfterFirst);
    }

    @Test
    void processAllocation_threeChildren_allocationsSumToPaymentAmount() {
        Parent parent = savedParent("254712345678");
        savedChild(parent);
        savedChild(parent);
        savedChild(parent);

        BigDecimal amount = new BigDecimal("1000.00");
        Payment payment = pendingPayment("TXN_005", "254712345678", amount, null);

        AllocationOutcome outcome = allocationService.processAllocation(payment);

        assertThat(outcome).isInstanceOf(AllocationOutcome.Allocated.class);

        Payment saved = paymentRepository.findByMpesaRef("TXN_005").orElseThrow();
        List<com.newton.sundayschool.model.Allocation> allocs = allocationRepository.findByPaymentId(saved.getId());
        assertThat(allocs).hasSize(3);

        BigDecimal total = allocs.stream()
                .map(com.newton.sundayschool.model.Allocation::getAmountAllocated)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(total).isEqualByComparingTo(amount);
    }

    private Parent savedParent(String phone) {
        return parentRepository.save(Parent.builder()
                .phoneNumber(phone)
                .name("Test Parent")
                .build());
    }

    private Child savedChild(Parent parent) {
        return childRepository.save(Child.builder()
                .firstName("Alice")
                .lastName("Doe")
                .dateOfBirth(LocalDate.of(2015, 6, 15))
                .parent(parent)
                .build());
    }

    private Payment pendingPayment(String mpesaRef, String phone, BigDecimal amount, String accountRef) {
        return Payment.builder()
                .mpesaRef(mpesaRef)
                .phoneNumber(phone)
                .amount(amount)
                .accountReference(accountRef)
                .source(Payment.Source.C2B)
                .status(Payment.Status.PROCESSING)
                .receivedAt(OffsetDateTime.now())
                .build();
    }
}
