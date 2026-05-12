package com.newton.sundayschool.config;

import com.africastalking.AfricasTalking;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "africastalking")
@Getter
@Setter
public class AfricasTalkingConfig {

    private String apiKey;
    private String username;
    private String senderId;
    private String environment;

    @Bean
    public com.africastalking.SmsService atSmsService() {
        AfricasTalking.initialize(username, apiKey);
        return AfricasTalking.getService(AfricasTalking.SERVICE_SMS);
    }
}
