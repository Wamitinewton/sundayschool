package com.newton.sundayschool.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class BirthdayResponse {
    private String month;
    private List<BirthdayChild> birthdays;

    @Data
    @Builder
    public static class BirthdayChild {
        private UUID id;
        private String name;
        private LocalDate birthDate;
        private int age;
        private long daysUntil;
    }
}
