package com.anupam.claimsai.mock.status;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/claims")
public class ExternalClaimProgressController {

    private final ExternalClaimProgressService service;

    public ExternalClaimProgressController(ExternalClaimProgressService service) {
        this.service = service;
    }

    @GetMapping("/{id}/external-progress")
    public ExternalClaimProgressResponse get(@PathVariable UUID id) {
        return service.get(id);
    }
}
