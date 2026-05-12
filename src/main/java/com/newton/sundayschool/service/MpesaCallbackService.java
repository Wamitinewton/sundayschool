package com.newton.sundayschool.service;

import com.newton.sundayschool.dto.request.MpesaC2bRequest;
import com.newton.sundayschool.dto.request.MpesaStkCallback;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.repository.PaymentRepository;
import com.newton.sundayschool.util.PhoneNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;

@Service
@RequiredArgsConstructor
@Slf4j
public class MpesaCallbackService {

    private final PaymentRepository paymentRepository;
    private final AllocationService allocationService;
    private final SmsService smsService;
    private final PhoneNormalizer phoneNormalizer;

    public void handleC2bConfirmation(MpesaC2bRequest req) {
        String transId = req.getTransId();

        if (paymentRepository.existsByMpesaRef(transId)) {
            log.info("Duplicate C2B callback for TransID {}. Ignored.", transId);
            return;
        }

        String phone = phoneNormalizer.normalise(req.getMsisdn());
        BigDecimal amount = new BigDecimal(req.getTransAmount());

        Payment payment = Payment.builder()
                .phoneNumber(phone)
                .amount(amount)
                .mpesaRef(transId)
                .accountReference(req.getBillRefNumber() != null
                        ? req.getBillRefNumber().trim()
                        : null)
                .source(Payment.Source.C2B)
                .status(Payment.Status.PROCESSING)
                .receivedAt(parseTransTime(req.getTransTime()))
                .build();

        AllocationOutcome outcome = allocationService.processAllocation(payment);
        smsService.sendAllocationSms(phone, amount, outcome);
    }

    public void handleStkCallback(MpesaStkCallback callback) {
        var stk = callback.getBody().getStkCallback();
        String checkoutId = stk.getCheckoutRequestId();

        if (stk.getResultCode() != 0) {
            paymentRepository.findByCheckoutRequestId(checkoutId).ifPresent(p -> {
                p.setStatus(Payment.Status.CANCELLED);
                paymentRepository.save(p);
                log.info("STK push cancelled for checkoutId={}: {}", checkoutId, stk.getResultDesc());
            });
            return;
        }

        String receiptNumber = String.valueOf(callback.getMetadataValue("MpesaReceiptNumber"));
        Object amountVal     = callback.getMetadataValue("Amount");
        Object phoneVal      = callback.getMetadataValue("PhoneNumber");

        if (receiptNumber == null || "null".equals(receiptNumber)) {
            log.error("STK callback missing MpesaReceiptNumber for checkoutId={}", checkoutId);
            return;
        }

        if (paymentRepository.existsByMpesaRef(receiptNumber)) {
            log.info("Duplicate STK callback for receipt {}. Ignored.", receiptNumber);
            return;
        }

        String phone = phoneNormalizer.normalise(String.valueOf(phoneVal));
        BigDecimal amount = new BigDecimal(String.valueOf(amountVal));

        paymentRepository.findByCheckoutRequestId(checkoutId).ifPresent(pending -> {
            pending.setMpesaRef(receiptNumber);
            pending.setPhoneNumber(phone);
            pending.setAmount(amount);
            pending.setStatus(Payment.Status.PROCESSING);
            paymentRepository.save(pending);

            AllocationOutcome outcome = allocationService.processAllocation(pending);
            smsService.sendAllocationSms(phone, amount, outcome);
        });
    }

    private OffsetDateTime parseTransTime(String transTime) {
        try {
            return OffsetDateTime.parse(transTime,
                    DateTimeFormatter.ofPattern("yyyyMMddHHmmss")
                            .withZone(java.time.ZoneOffset.UTC));
        } catch (Exception e) {
            // Safaricom occasionally sends malformed timestamps — fall back to now
            log.warn("Could not parse TransTime '{}', using now()", transTime);
            return OffsetDateTime.now();
        }
    }
}
