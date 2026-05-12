package com.newton.sundayschool.util;

import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;

@Component
public class DateUtil {

    public int calculateAge(LocalDate dateOfBirth) {
        return Period.between(dateOfBirth, LocalDate.now()).getYears();
    }

    public long daysUntilNextBirthday(LocalDate dateOfBirth) {
        LocalDate today = LocalDate.now();
        LocalDate nextBirthday = dateOfBirth.withYear(today.getYear());
        if (!nextBirthday.isAfter(today)) {
            nextBirthday = nextBirthday.plusYears(1);
        }
        return today.until(nextBirthday, ChronoUnit.DAYS);
    }
}
