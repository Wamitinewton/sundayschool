package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.response.BirthdayFundResponse;
import com.newton.sundayschool.dto.response.BirthdayResponse;
import com.newton.sundayschool.service.BirthdayService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/birthdays")
@RequiredArgsConstructor
public class BirthdayController {

    private final BirthdayService birthdayService;

    @GetMapping
    public ResponseEntity<BirthdayResponse> getBirthdays() {
        return ResponseEntity.ok(birthdayService.getBirthdaysThisMonth());
    }

    @GetMapping("/fund")
    public ResponseEntity<BirthdayFundResponse> getFund() {
        return ResponseEntity.ok(birthdayService.getBirthdayFund());
    }

    @PostMapping("/fund/expense")
    public ResponseEntity<Map<String, Object>> recordFundExpense(
            @RequestBody Map<String, Object> req) {
        // Phase 2: debit birthday fund, save SpecialFundTransaction (direction=OUT)
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                .body(Map.of("error", "Not yet implemented"));
    }
}
