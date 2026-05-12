package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class BirthdayFundResponse {
    private BigDecimal balance;
    private List<RecentDeposit> recentDeposits;

    @Data
    @Builder
    public static class RecentDeposit {
        private UUID id;
        private BigDecimal amount;
        private OffsetDateTime receivedAt;
    }
}
