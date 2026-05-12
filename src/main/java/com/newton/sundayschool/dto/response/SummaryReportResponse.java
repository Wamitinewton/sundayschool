package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
public class SummaryReportResponse {
    private BigDecimal totalContributions;
    private BigDecimal totalExpenses;
    private BigDecimal netBalance;
    private BigDecimal birthdayFundBalance;
    private Period period;

    @Data
    @Builder
    public static class Period {
        private LocalDate from;
        private LocalDate to;
    }
}
