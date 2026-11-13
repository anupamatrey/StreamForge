package com.anupam.claimsai.mock.claimscenter;

import com.anupam.claimsai.dto.PageResponse;
import com.anupam.claimsai.exception.BadRequestException;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/mock/claims-center/claims")
@ConditionalOnProperty(prefix = "claims.demo", name = "enabled", havingValue = "true")
public class MockClaimsCenterController {

    private final MockClaimsCenterService service;

    public MockClaimsCenterController(MockClaimsCenterService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<MockClaimResponse> register(@Valid @RequestBody MockClaimRegistrationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.register(request));
    }

    @GetMapping
    public PageResponse<MockClaimResponse> list(@PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return PageResponse.of(service.list(pageable), c -> c);
    }

    @GetMapping("/{externalClaimReference}")
    public MockClaimResponse get(@PathVariable String externalClaimReference) {
        return service.get(externalClaimReference);
    }

    @PostMapping("/{externalClaimReference}/settlement/approve")
    public MockClaimResponse approve(@PathVariable String externalClaimReference,
                                     @RequestHeader("X-Demo-Adjuster-Id") String adjusterId,
                                     @Valid @RequestBody SettlementApprovalRequest request) {
        requireAdjuster(adjusterId, request.adjusterId());
        return service.approve(externalClaimReference, request);
    }

    @PostMapping("/{externalClaimReference}/settlement/reject")
    public MockClaimResponse reject(@PathVariable String externalClaimReference,
                                    @RequestHeader("X-Demo-Adjuster-Id") String adjusterId,
                                    @Valid @RequestBody SettlementRejectionRequest request) {
        requireAdjuster(adjusterId, request.adjusterId());
        return service.reject(externalClaimReference, request);
    }

    private static void requireAdjuster(String header, String body) {
        if (header == null || header.isBlank() || !header.equals(body)) {
            throw new BadRequestException("Settlement actions require a matching X-Demo-Adjuster-Id header");
        }
    }
}
