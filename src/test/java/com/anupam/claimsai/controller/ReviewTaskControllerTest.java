package com.anupam.claimsai.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.dto.ReviewTaskResponse;
import com.anupam.claimsai.entity.ReviewTaskStatus;
import com.anupam.claimsai.entity.ReviewTaskType;
import com.anupam.claimsai.exception.GlobalExceptionHandler;
import com.anupam.claimsai.exception.NotFoundException;
import com.anupam.claimsai.service.ReviewService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.web.config.EnableSpringDataWebSupport;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {ReviewTaskController.class, ReviewController.class})
@ContextConfiguration(classes = {ReviewTaskController.class, ReviewController.class, GlobalExceptionHandler.class,
        ReviewTaskControllerTest.TestConfig.class})
class ReviewTaskControllerTest {

    @org.springframework.context.annotation.Configuration
    @EnableSpringDataWebSupport
    static class TestConfig {
    }

    @Autowired
    MockMvc mvc;

    @MockitoBean
    ReviewService reviewService;

    private static ReviewTaskResponse sample(UUID id) {
        return new ReviewTaskResponse(id, UUID.randomUUID(), null, null, ReviewTaskType.REPORT_APPROVAL, "reason",
                ReviewTaskStatus.OPEN, null, Instant.now(), null);
    }

    @Test
    void listReturnsOpenTasksByDefault() throws Exception {
        when(reviewService.listOpen(eq(ReviewTaskStatus.OPEN), any()))
                .thenReturn(new PageImpl<>(List.of(sample(UUID.randomUUID()))));

        mvc.perform(get("/api/v1/review-tasks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));
    }

    @Test
    void completeMarksTaskDone() throws Exception {
        UUID id = UUID.randomUUID();
        ReviewTaskResponse done = new ReviewTaskResponse(id, UUID.randomUUID(), null, null,
                ReviewTaskType.REPORT_APPROVAL, "reason", ReviewTaskStatus.DONE, "adj-1", Instant.now(),
                Instant.now());
        when(reviewService.completeTask(eq(id), any())).thenReturn(done);

        mvc.perform(post("/api/v1/review-tasks/" + id + "/complete").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"assignedTo\":\"adj-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DONE"));
    }

    @Test
    void completeUnknownTaskReturns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(reviewService.completeTask(eq(id), any())).thenThrow(new NotFoundException("not found"));

        mvc.perform(post("/api/v1/review-tasks/" + id + "/complete")).andExpect(status().isNotFound());
    }

    @Test
    void reviewFindingConfirmReturns204() throws Exception {
        UUID id = UUID.randomUUID();

        mvc.perform(post("/api/v1/findings/" + id + "/review").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"CONFIRM\",\"adjusterId\":\"adj-1\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void reviewFieldWithoutAdjusterIdIsRejected() throws Exception {
        UUID id = UUID.randomUUID();

        mvc.perform(post("/api/v1/fields/" + id + "/review").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"CONFIRM\"}"))
                .andExpect(status().isBadRequest());
    }
}
