package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class ParentReportResponse {
    private UUID parentId;
    private String parentName;
    private String phoneNumber;
    private BigDecimal totalPaid;
    private List<PaymentEntry> payments;

    @Data
    @Builder
    public static class PaymentEntry {
        private UUID paymentId;
        private String mpesaRef;
        private BigDecimal amount;
        private String status;
        private OffsetDateTime receivedAt;
    }
}
