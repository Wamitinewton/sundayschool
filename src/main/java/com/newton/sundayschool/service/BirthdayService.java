package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.response.BirthdayFundResponse;
import com.newton.sundayschool.dto.response.BirthdayResponse;
import com.newton.sundayschool.repository.ChildRepository;
import com.newton.sundayschool.repository.SpecialFundRepository;
import com.newton.sundayschool.repository.SpecialFundTransactionRepository;
import com.newton.sundayschool.util.DateUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BirthdayService {

    private final ChildRepository childRepository;
    private final SpecialFundRepository specialFundRepository;
    private final SpecialFundTransactionRepository specialFundTransactionRepository;
    private final DateUtil dateUtil;

    @Transactional(readOnly = true)
    public BirthdayResponse getBirthdaysThisMonth() {
        int month = LocalDate.now().getMonthValue();
        String monthLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));

        var birthdays = childRepository.findByBirthMonth(month).stream()
                .map(c -> BirthdayResponse.BirthdayChild.builder()
                        .id(c.getId())
                        .name(c.getFirstName() + " " + c.getLastName())
                        .birthDate(c.getDateOfBirth())
                        .age(dateUtil.calculateAge(c.getDateOfBirth()))
                        .daysUntil(dateUtil.daysUntilNextBirthday(c.getDateOfBirth()))
                        .build())
                .collect(Collectors.toList());

        return BirthdayResponse.builder()
                .month(monthLabel)
                .birthdays(birthdays)
                .build();
    }

    @Transactional(readOnly = true)
    public BirthdayFundResponse getBirthdayFund() {
        var fund = specialFundRepository.findByName("BIRTHDAY")
                .orElseThrow(() -> new IllegalStateException("BIRTHDAY fund not found"));

        var recentDeposits = specialFundTransactionRepository
                .findTop10ByFundIdOrderByTransactedAtDesc(fund.getId()).stream()
                .filter(tx -> "IN".equals(tx.getDirection()))
                .map(tx -> BirthdayFundResponse.RecentDeposit.builder()
                        .id(tx.getId())
                        .amount(tx.getAmount())
                        .receivedAt(tx.getTransactedAt())
                        .build())
                .collect(Collectors.toList());

        return BirthdayFundResponse.builder()
                .balance(fund.getBalance())
                .recentDeposits(recentDeposits)
                .build();
    }
}
