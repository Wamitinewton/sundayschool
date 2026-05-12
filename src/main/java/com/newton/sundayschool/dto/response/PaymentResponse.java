package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class PaymentResponse {

    private UUID id;
    private String mpesaRef;
    private String phoneNumber;
    private BigDecimal amount;
    private String accountReference;
    private String source;
    private String status;
    private String flagReason;
    private ParentSummary parent;
    private OffsetDateTime receivedAt;

    @Data
    @Builder
    public static class ParentSummary {
        private UUID id;
        private String name;
    }
}
