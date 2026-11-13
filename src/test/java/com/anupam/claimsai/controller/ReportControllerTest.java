package com.anupam.claimsai.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.dto.ClaimReportResponse;
import com.anupam.claimsai.entity.ReportStatus;
import com.anupam.claimsai.exception.ConflictException;
import com.anupam.claimsai.exception.GlobalExceptionHandler;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.service.ReportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = ReportController.class)
@ContextConfiguration(classes = {ReportController.class, GlobalExceptionHandler.class})
class ReportControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ReportService reportService;

    private static ClaimReportResponse sample(UUID id) {
        return new ClaimReportResponse(id, UUID.randomUUID(), 1, ReportStatus.PENDING_REVIEW, "narrative",
                Map.of(), null, null, null, null, false, Instant.now());
    }

    @Test
    void getReturnsReport() throws Exception {
        UUID id = UUID.randomUUID();
        when(reportService.get(id)).thenReturn(sample(id));

        mvc.perform(get("/api/v1/reports/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()));
    }

    @Test
    void unknownReportReturns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(reportService.get(id)).thenThrow(new NotFoundException("Report not found: " + id));

        mvc.perform(get("/api/v1/reports/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void approveReturnsUpdatedReport() throws Exception {
        UUID id = UUID.randomUUID();
        when(reportService.approve(id)).thenReturn(sample(id));

        mvc.perform(post("/api/v1/reports/" + id + "/approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_REVIEW"));
    }

    @Test
    void approvingDraftReportReturns409() throws Exception {
        UUID id = UUID.randomUUID();
        when(reportService.approve(id)).thenThrow(new ConflictException("Report is DRAFT and cannot be approved"));

        mvc.perform(post("/api/v1/reports/" + id + "/approve")).andExpect(status().isConflict());
    }
}
