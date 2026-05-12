package com.newton.sundayschool.controller;

import com.newton.sundayschool.dto.response.*;
import com.newton.sundayschool.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/summary")
    public ResponseEntity<SummaryReportResponse> summary() {
        return ResponseEntity.ok(reportService.getSummary());
    }

    @GetMapping("/monthly")
    public ResponseEntity<MonthlyReportResponse> monthly(
            @RequestParam(defaultValue = "0") int year) {
        int resolvedYear = year == 0 ? LocalDate.now().getYear() : year;
        return ResponseEntity.ok(reportService.getMonthly(resolvedYear));
    }

    @GetMapping("/child/{childId}")
    public ResponseEntity<ChildReportResponse> childReport(@PathVariable UUID childId) {
        return ResponseEntity.ok(reportService.getChildReport(childId));
    }

    @GetMapping("/parent/{parentId}")
    public ResponseEntity<ParentReportResponse> parentReport(@PathVariable UUID parentId) {
        return ResponseEntity.ok(reportService.getParentReport(parentId));
    }
}
