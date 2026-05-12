package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class AllocationResponse {

    private UUID paymentId;
    private String mpesaRef;
    private BigDecimal totalAmount;
    private List<AllocationItem> allocations;

    @Data
    @Builder
    public static class AllocationItem {
        private UUID id;
        private ChildSummary child;
        private BigDecimal amountAllocated;
        private String allocatedBy;
        private OffsetDateTime createdAt;
    }

    @Data
    @Builder
    public static class ChildSummary {
        private UUID id;
        private String firstName;
        private String lastName;
    }
}
