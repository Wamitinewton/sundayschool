package com.newton.sundayschool.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class MpesaC2bResponse {

    @JsonProperty("ResultCode")
    private String resultCode;

    @JsonProperty("ResultDesc")
    private String resultDesc;

    public static MpesaC2bResponse accepted() {
        return MpesaC2bResponse.builder()
                .resultCode("0")
                .resultDesc("Accepted")
                .build();
    }

    public static MpesaC2bResponse success() {
        return MpesaC2bResponse.builder()
                .resultCode("00000000")
                .resultDesc("Success")
                .build();
    }
}
