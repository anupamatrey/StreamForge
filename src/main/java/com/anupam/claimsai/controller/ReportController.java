package com.anupam.claimsai.controller;

import java.util.UUID;

import com.anupam.claimsai.dto.ClaimReportResponse;
import com.anupam.claimsai.service.ReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private static final Logger log = LoggerFactory.getLogger(ReportController.class);

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/{id}")
    public ClaimReportResponse get(@PathVariable UUID id) {
        return reportService.get(id);
    }

    @PostMapping("/{id}/approve")
    public ClaimReportResponse approve(@PathVariable UUID id) {
        log.info("Received report approval request for report {}", id);
        ClaimReportResponse report = reportService.approve(id);
        log.info("Approved report {}", id);
        return report;
    }
}
