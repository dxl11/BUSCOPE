package com.buscope.api.controller;

import com.buscope.analyzer.report.ReportGenerator;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reports")
@Slf4j
public class ReportController {

    @Autowired
    private ReportGenerator reportGenerator;

    @GetMapping("/executions/{executionId}")
    public ResponseEntity<?> getReport(@PathVariable Long executionId) {
        try {
            ReportGenerator.PerformanceReport report = reportGenerator.generateReport(executionId);
            return ResponseEntity.ok(report);
        } catch (Exception e) {
            log.error("Failed to generate report", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new ErrorResponse(e.getMessage()));
        }
    }

    @Data
    public static class ErrorResponse {
        private String error;

        public ErrorResponse(String error) {
            this.error = error;
        }
    }
}
