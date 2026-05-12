package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class ParentResponse {
    private UUID id;
    private String name;
    private String phoneNumber;
    private List<ChildSummary> children;
    private BigDecimal totalContributions;
    private OffsetDateTime createdAt;

    @Data
    @Builder
    public static class ChildSummary {
        private UUID id;
        private String firstName;
        private String lastName;
    }
}
