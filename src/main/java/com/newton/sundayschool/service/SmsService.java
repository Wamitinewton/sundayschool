package com.newton.sundayschool.service;

import com.newton.sundayschool.config.AfricasTalkingConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
@Slf4j
public class SmsService {

    private final com.africastalking.SmsService atSmsService;
    private final AfricasTalkingConfig atConfig;

    @Async
    public void sendAllocationSms(String phone, BigDecimal amount, AllocationOutcome outcome) {
        try {
            String message = buildMessage(amount, outcome);
            atSmsService.send(message, atConfig.getSenderId(), new String[]{phone}, true);
            log.info("SMS sent to {}", phone);
        } catch (Exception e) {
            log.warn("SMS delivery failed for {}: {}", phone, e.getMessage());
        }
    }

    private String buildMessage(BigDecimal amount, AllocationOutcome outcome) {
        if (outcome instanceof AllocationOutcome.Allocated) {
            return "Thank you! KES " + amount + " received and allocated to your child(ren). God bless you.";
        } else if (outcome instanceof AllocationOutcome.AllocatedBirthday) {
            return "Thank you! KES " + amount + " received and added to the birthday fund. God bless you.";
        } else {
            return "Thank you! KES " + amount + " received. Please contact the admin to complete allocation.";
        }
    }
}
