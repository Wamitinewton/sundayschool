package com.newton.sundayschool.dto.request;

import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
public class UpdateChildRequest {
    private String firstName;
    private String lastName;
    private LocalDate dateOfBirth;
    private UUID parentId;
}
