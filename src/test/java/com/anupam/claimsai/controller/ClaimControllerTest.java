package com.anupam.claimsai.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.anupam.claimsai.config.ClaimsCorsProperties;
import com.anupam.claimsai.config.ClaimsWebConfig;
import com.anupam.claimsai.dto.ClaimReportResponse;
import com.anupam.claimsai.dto.ClaimResponse;
import com.anupam.claimsai.entity.ReportStatus;
import com.anupam.claimsai.exception.GlobalExceptionHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.test.context.ContextConfiguration;
import com.anupam.claimsai.dto.FileUploadResult;
import com.anupam.claimsai.dto.UploadResponse;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.entity.LineOfBusiness;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.pipeline.PipelineService;
import com.anupam.claimsai.service.ClaimDetailService;
import com.anupam.claimsai.service.ClaimService;
import com.anupam.claimsai.service.FileUploadService;
import com.anupam.claimsai.service.ReportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {ClaimController.class, FileController.class})
@ContextConfiguration(classes = {ClaimController.class, FileController.class, GlobalExceptionHandler.class,
        ClaimsWebConfig.class, ClaimControllerTest.TestConfig.class})
class ClaimControllerTest {

    @Configuration
    @EnableSpringDataWebSupport
    static class TestConfig {
        @Bean
        ClaimsCorsProperties corsProperties() {
            return new ClaimsCorsProperties(List.of());
        }
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ClaimService claimService;

    @MockitoBean
    FileUploadService fileUploadService;

    @MockitoBean
    PipelineService pipelineService;

    @MockitoBean
    ClaimDetailService claimDetailService;

    @MockitoBean
    ReportService reportService;

    private static ClaimResponse sample(UUID id) {
        return new ClaimResponse(id, "CLM-20260101-ABC123", "POL-1", LineOfBusiness.AUTO, null, null, null, null,
                ClaimStatus.OPEN, null, Instant.now(), Instant.now());
    }

    @Test
    void createReturns201() throws Exception {
        UUID id = UUID.randomUUID();
        when(claimService.create(any())).thenReturn(sample(id));

        mvc.perform(post("/api/v1/claims").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"policyNumber\":\"POL-1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void createWithoutPolicyNumberIsRejectedWithErrorJson() throws Exception {
        mvc.perform(post("/api/v1/claims").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.details[0]").value(org.hamcrest.Matchers.containsString("policyNumber")));
    }

    @Test
    void unknownClaimReturns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(claimService.get(id)).thenThrow(new NotFoundException("Claim not found: " + id));

        mvc.perform(get("/api/v1/claims/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void listIsPaginated() throws Exception {
        when(claimService.list(any(), any())).thenReturn(new PageImpl<>(List.of(sample(UUID.randomUUID()))));

        mvc.perform(get("/api/v1/claims?page=0&size=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void patchUpdatesClaim() throws Exception {
        UUID id = UUID.randomUUID();
        when(claimService.update(eq(id), any())).thenReturn(sample(id));

        mvc.perform(patch("/api/v1/claims/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lossLocation\":\"Boston\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void uploadAcceptsMultipleFiles() throws Exception {
        UUID id = UUID.randomUUID();
        when(fileUploadService.upload(eq(id), any(), any())).thenReturn(new UploadResponse(
                List.of(FileUploadResult.accepted("a.jpg", UUID.randomUUID()),
                        FileUploadResult.rejected("b.exe", "Unsupported file type")), List.of()));

        mvc.perform(multipart("/api/v1/claims/" + id + "/files")
                        .file(new MockMultipartFile("files", "a.jpg", "image/jpeg", new byte[]{1}))
                        .file(new MockMultipartFile("files", "b.exe", "application/octet-stream", new byte[]{2})))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[1].accepted").value(false));
    }

    @Test
    void processReturns202WithQueuedCount() throws Exception {
        UUID id = UUID.randomUUID();
        when(pipelineService.triggerClaim(id)).thenReturn(2);

        mvc.perform(post("/api/v1/claims/" + id + "/process"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.queuedFiles").value(2));
    }

    @Test
    void retryReturnsAcceptedWithClaimAndOneQueuedFile() throws Exception {
        UUID fileId = UUID.randomUUID();
        UUID claimId = UUID.randomUUID();
        when(pipelineService.retryFile(fileId)).thenReturn(claimId);

        mvc.perform(post("/api/v1/files/" + fileId + "/retry"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.claimId").value(claimId.toString()))
                .andExpect(jsonPath("$.queuedFiles").value(1));
    }

    @Test
    void retryReturnsStructuredQueueFailure() throws Exception {
        UUID fileId = UUID.randomUUID();
        when(pipelineService.retryFile(fileId))
                .thenThrow(new com.anupam.claimsai.pipeline.QueueFullException("full", null));
        mvc.perform(post("/api/v1/files/" + fileId + "/retry"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("Processing queue is full; retry later"));
    }

    @Test
    void retryReturnsStructuredNotFoundAndConflict() throws Exception {
        UUID missing = UUID.randomUUID();
        UUID ineligible = UUID.randomUUID();
        when(pipelineService.retryFile(missing)).thenThrow(new NotFoundException("File not found"));
        when(pipelineService.retryFile(ineligible))
                .thenThrow(new com.anupam.claimsai.exception.ConflictException("File is not eligible"));
        mvc.perform(post("/api/v1/files/" + missing + "/retry"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("File not found"));
        mvc.perform(post("/api/v1/files/" + ineligible + "/retry"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("File is not eligible"));
    }

    @Test
    void timelineReturnsProcessingRuns() throws Exception {
        UUID id = UUID.randomUUID();
        when(claimDetailService.timeline(id)).thenReturn(List.of());

        mvc.perform(get("/api/v1/claims/" + id + "/timeline"))
                .andExpect(status().isOk());
    }

    @Test
    void reportsListReturnsPaginatedReports() throws Exception {
        UUID id = UUID.randomUUID();
        ClaimReportResponse report = new ClaimReportResponse(UUID.randomUUID(), id, 1, ReportStatus.PENDING_REVIEW,
                "narrative", Map.of(), null, null, null, null, false, Instant.now());
        when(reportService.listForClaim(any(), any())).thenReturn(new PageImpl<>(List.of(report)));

        mvc.perform(get("/api/v1/claims/" + id + "/reports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));
    }

    @Test
    void invalidUuidReturns400() throws Exception {
        mvc.perform(get("/api/v1/claims/not-a-uuid")).andExpect(status().isBadRequest());
    }
}
