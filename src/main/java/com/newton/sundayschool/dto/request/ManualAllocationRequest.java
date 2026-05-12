package com.newton.sundayschool.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Data
public class ManualAllocationRequest {

    @NotNull
    private UUID paymentId;

    @NotEmpty
    @Valid
    private List<AllocationItem> allocations;

    @Data
    public static class AllocationItem {
        @NotNull
        private UUID childId;
        @NotNull
        @Positive
        private BigDecimal amount;
    }
}
