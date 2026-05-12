package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StkPushInitiateResponse {
    private String checkoutRequestId;
    private String message;
}
