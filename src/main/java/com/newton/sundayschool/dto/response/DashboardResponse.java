package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class DashboardResponse {
    private BigDecimal totalGeneralContributions;
    private BigDecimal birthdayFundBalance;
    private long pendingTriageCount;
    private List<ActivityItem> recentActivity;

    @Data
    @Builder
    public static class ActivityItem {
        private UUID id;
        private String description;
        private OffsetDateTime timestamp;
        private String type;
    }
}
