package com.newton.sundayschool.util;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DateUtilTest {

    private final DateUtil dateUtil = new DateUtil();

    @Test
    void calculateAge_withBirthday20YearsAgo_returns20() {
        LocalDate dob = LocalDate.now().minusYears(20);
        assertThat(dateUtil.calculateAge(dob)).isEqualTo(20);
    }

    @Test
    void calculateAge_withBirthdayToday_returnsCorrectAge() {
        LocalDate dob = LocalDate.now().minusYears(5);
        assertThat(dateUtil.calculateAge(dob)).isEqualTo(5);
    }

    @Test
    void calculateAge_withBirthdayNotYetReachedThisYear_doesNotCountThisYear() {
        LocalDate dob = LocalDate.now().plusDays(1).minusYears(10);
        assertThat(dateUtil.calculateAge(dob)).isEqualTo(9);
    }

    @Test
    void daysUntilNextBirthday_withUpcomingBirthdayTomorrow_returnsOne() {
        LocalDate dob = LocalDate.now().plusDays(1).minusYears(7);
        assertThat(dateUtil.daysUntilNextBirthday(dob)).isEqualTo(1);
    }

    @Test
    void daysUntilNextBirthday_withBirthdayToday_rollsToNextYear() {
        LocalDate dob = LocalDate.now().minusYears(5);
        long days = dateUtil.daysUntilNextBirthday(dob);
        assertThat(days).isBetween(365L, 366L);
    }

    @Test
    void daysUntilNextBirthday_withPastBirthdayThisYear_pointsToNextYear() {
        LocalDate dob = LocalDate.now().minusDays(1).minusYears(5);
        long days = dateUtil.daysUntilNextBirthday(dob);
        assertThat(days).isGreaterThan(0L).isLessThanOrEqualTo(366L);
    }
}
