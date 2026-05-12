package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
public class ChildResponse {
    private UUID id;
    private String firstName;
    private String lastName;
    private LocalDate dateOfBirth;
    private int age;
    private ParentSummary parent;

    @Data
    @Builder
    public static class ParentSummary {
        private UUID id;
        private String name;
        private String phoneNumber;
    }
}
