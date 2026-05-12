package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class ChildReportResponse {
    private UUID childId;
    private String childName;
    private BigDecimal totalAllocated;
    private List<AllocationEntry> allocations;

    @Data
    @Builder
    public static class AllocationEntry {
        private UUID allocationId;
        private BigDecimal amount;
        private String allocatedBy;
        private OffsetDateTime createdAt;
        private String mpesaRef;
    }
}
