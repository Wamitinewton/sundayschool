package com.newton.sundayschool.service;

import com.newton.sundayschool.config.MpesaConfig;
import com.newton.sundayschool.dto.request.StkPushRequest;
import com.newton.sundayschool.dto.response.StkPushInitiateResponse;
import com.newton.sundayschool.exception.MpesaException;
import com.newton.sundayschool.exception.ResourceNotFoundException;
import com.newton.sundayschool.model.Parent;
import com.newton.sundayschool.model.Payment;
import com.newton.sundayschool.repository.ParentRepository;
import com.newton.sundayschool.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Map;

import static java.util.Map.entry;

@Service
@RequiredArgsConstructor
@Slf4j
public class StkPushService {

    private final MpesaConfig mpesaConfig;
    private final DarajaTokenService darajaTokenService;
    private final ParentRepository parentRepository;
    private final PaymentRepository paymentRepository;
    private final WebClient.Builder webClientBuilder;

    @Transactional
    public StkPushInitiateResponse initiate(StkPushRequest req) {
        Parent parent = parentRepository.findById(req.getParentId())
                .orElseThrow(() -> new ResourceNotFoundException("Parent not found: " + req.getParentId()));

        String timestamp = OffsetDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        String password = Base64.getEncoder().encodeToString(
                (mpesaConfig.getShortcode() + mpesaConfig.getPasskey() + timestamp).getBytes());

        Map<String, Object> body = Map.ofEntries(
                entry("BusinessShortCode", mpesaConfig.getShortcode()),
                entry("Password", password),
                entry("Timestamp", timestamp),
                entry("TransactionType", "CustomerPayBillOnline"),
                entry("Amount", req.getAmount().intValue()),
                entry("PartyA", parent.getPhoneNumber()),
                entry("PartyB", mpesaConfig.getShortcode()),
                entry("PhoneNumber", parent.getPhoneNumber()),
                entry("CallBackURL", mpesaConfig.getCallbackBaseUrl() + "/api/mpesa/stk/callback"),
                entry("AccountReference", req.getAccountReference()),
                entry("TransactionDesc", req.getDescription())
        );

        try {
            Map<?, ?> response = webClientBuilder.build()
                    .post()
                    .uri(mpesaConfig.getBaseUrl() + "/mpesa/stkpush/v1/processrequest")
                    .header("Authorization", "Bearer " + darajaTokenService.getAccessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .block();

            String checkoutId = (String) response.get("CheckoutRequestID");
            String responseCode = (String) response.get("ResponseCode");

            if (!"0".equals(responseCode)) {
                throw new MpesaException("STK push rejected by Daraja: " + response.get("ResponseDescription"));
            }

            Payment pending = Payment.builder()
                    .phoneNumber(parent.getPhoneNumber())
                    .amount(req.getAmount())
                    .mpesaRef("STK_PENDING_" + checkoutId)
                    .accountReference(req.getAccountReference())
                    .source(Payment.Source.STK_PUSH)
                    .status(Payment.Status.PROCESSING)
                    .parent(parent)
                    .checkoutRequestId(checkoutId)
                    .build();
            paymentRepository.save(pending);

            log.info("STK push initiated for parent {}: checkoutId={}", parent.getId(), checkoutId);
            return StkPushInitiateResponse.builder()
                    .checkoutRequestId(checkoutId)
                    .message("STK push sent. Awaiting parent confirmation.")
                    .build();

        } catch (MpesaException e) {
            throw e;
        } catch (Exception e) {
            log.error("STK push initiation failed", e);
            throw new MpesaException("STK push failed: " + e.getMessage());
        }
    }
}
