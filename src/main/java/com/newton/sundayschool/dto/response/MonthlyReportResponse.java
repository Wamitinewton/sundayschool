package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
public class MonthlyReportResponse {
    private int year;
    private List<MonthEntry> months;

    @Data
    @Builder
    public static class MonthEntry {
        private String month;
        private BigDecimal contributions;
        private BigDecimal expenses;
        private BigDecimal net;
    }
}
