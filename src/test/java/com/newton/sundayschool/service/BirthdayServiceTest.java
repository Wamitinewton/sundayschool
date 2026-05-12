package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.BirthdayFundResponse;
import com.newton.sundayschool.dto.response.BirthdayResponse;
import com.newton.sundayschool.model.Child;
import com.newton.sundayschool.model.SpecialFund;
import com.newton.sundayschool.model.SpecialFundTransaction;
import com.newton.sundayschool.repository.ChildRepository;
import com.newton.sundayschool.repository.SpecialFundRepository;
import com.newton.sundayschool.repository.SpecialFundTransactionRepository;
import com.newton.sundayschool.util.DateUtil;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BirthdayServiceTest {

    @Mock private ChildRepository childRepository;
    @Mock private SpecialFundRepository specialFundRepository;
    @Mock private SpecialFundTransactionRepository specialFundTransactionRepository;
    @Mock private DateUtil dateUtil;

    @InjectMocks
    private BirthdayService birthdayService;

    @Test
    void getBirthdaysThisMonth_withMatchingChildren_returnsPopulatedList() {
        LocalDate dob = LocalDate.now().withDayOfMonth(1);
        Child child = child(UUID.randomUUID(), "James", "Kariuki", dob);
        when(childRepository.findByBirthMonth(anyInt())).thenReturn(List.of(child));
        when(dateUtil.calculateAge(dob)).thenReturn(8);
        when(dateUtil.daysUntilNextBirthday(dob)).thenReturn(5L);

        BirthdayResponse response = birthdayService.getBirthdaysThisMonth();

        assertThat(response.getBirthdays()).hasSize(1);
        assertThat(response.getBirthdays().get(0).getName()).isEqualTo("James Kariuki");
        assertThat(response.getBirthdays().get(0).getAge()).isEqualTo(8);
        assertThat(response.getBirthdays().get(0).getDaysUntil()).isEqualTo(5L);
    }

    @Test
    void getBirthdaysThisMonth_withNoChildren_returnsEmptyList() {
        when(childRepository.findByBirthMonth(anyInt())).thenReturn(List.of());

        BirthdayResponse response = birthdayService.getBirthdaysThisMonth();

        assertThat(response.getBirthdays()).isEmpty();
        assertThat(response.getMonth()).isNotBlank();
    }

    @Test
    void getBirthdayFund_withSeededFund_returnsBalanceAndDeposits() {
        UUID fundId = UUID.randomUUID();
        SpecialFund fund = fund(fundId, new BigDecimal("1500.00"));
        SpecialFundTransaction deposit = transaction(fundId, "IN", new BigDecimal("500.00"));
        SpecialFundTransaction withdrawal = transaction(fundId, "OUT", new BigDecimal("100.00"));

        when(specialFundRepository.findByName("BIRTHDAY")).thenReturn(Optional.of(fund));
        when(specialFundTransactionRepository.findTop10ByFundIdOrderByTransactedAtDesc(fundId))
                .thenReturn(List.of(deposit, withdrawal));

        BirthdayFundResponse response = birthdayService.getBirthdayFund();

        assertThat(response.getBalance()).isEqualByComparingTo("1500.00");
        // Only IN transactions appear as recent deposits
        assertThat(response.getRecentDeposits()).hasSize(1);
        assertThat(response.getRecentDeposits().get(0).getAmount()).isEqualByComparingTo("500.00");
    }

    @Test
    void getBirthdayFund_withMissingFund_throwsIllegalState() {
        when(specialFundRepository.findByName("BIRTHDAY")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> birthdayService.getBirthdayFund())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("BIRTHDAY fund not found");
    }

    private Child child(UUID id, String first, String last, LocalDate dob) {
        return Child.builder()
                .id(id)
                .firstName(first)
                .lastName(last)
                .dateOfBirth(dob)
                .build();
    }

    private SpecialFund fund(UUID id, BigDecimal balance) {
        return SpecialFund.builder()
                .id(id)
                .name("BIRTHDAY")
                .balance(balance)
                .build();
    }

    private SpecialFundTransaction transaction(UUID fundId, String direction, BigDecimal amount) {
        return SpecialFundTransaction.builder()
                .id(UUID.randomUUID())
                .fund(SpecialFund.builder().id(fundId).build())
                .amount(amount)
                .direction(direction)
                .transactedAt(OffsetDateTime.now())
                .build();
    }
}
