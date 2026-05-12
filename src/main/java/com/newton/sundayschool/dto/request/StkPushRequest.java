package com.newton.sundayschool.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.util.UUID;

@Data
public class StkPushRequest {

    @NotNull
    private UUID parentId;

    @NotNull
    @Positive
    @Max(1_000_000)
    private BigDecimal amount;

    @NotBlank
    @Size(max = 12)
    private String accountReference;

    @NotBlank
    @Size(max = 13)
    private String description;
}
