package com.anupam.claimsai.controller;

import java.util.List;
import java.util.UUID;

import com.anupam.claimsai.dto.ClaimFileResponse;
import com.anupam.claimsai.dto.ClaimReportResponse;
import com.anupam.claimsai.dto.ClaimResponse;
import com.anupam.claimsai.dto.CreateClaimRequest;
import com.anupam.claimsai.dto.DamageFindingResponse;
import com.anupam.claimsai.dto.DocumentExtractionResponse;
import com.anupam.claimsai.dto.FraudSignalResponse;
import com.anupam.claimsai.dto.PageResponse;
import com.anupam.claimsai.dto.ProcessResponse;
import com.anupam.claimsai.dto.ProcessingRunResponse;
import com.anupam.claimsai.pipeline.PipelineService;
import com.anupam.claimsai.dto.UpdateClaimRequest;
import com.anupam.claimsai.dto.UploadResponse;
import com.anupam.claimsai.entity.ClaimStatus;
import com.anupam.claimsai.service.ClaimDetailService;
import com.anupam.claimsai.service.ClaimService;
import com.anupam.claimsai.service.FileUploadService;
import com.anupam.claimsai.service.ReportService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/claims")
public class ClaimController {

    private static final Logger log = LoggerFactory.getLogger(ClaimController.class);

    private final ClaimService claimService;
    private final FileUploadService fileUploadService;
    private final PipelineService pipelineService;
    private final ClaimDetailService claimDetailService;
    private final ReportService reportService;

    public ClaimController(ClaimService claimService, FileUploadService fileUploadService,
                           PipelineService pipelineService, ClaimDetailService claimDetailService,
                           ReportService reportService) {
        this.pipelineService = pipelineService;
        this.claimService = claimService;
        this.fileUploadService = fileUploadService;
        this.claimDetailService = claimDetailService;
        this.reportService = reportService;
    }

    @PostMapping
    public ResponseEntity<ClaimResponse> create(@Valid @RequestBody CreateClaimRequest request) {
        log.info("Received claim creation request (lossDateProvided={}, lossLocationProvided={}, "
                        + "lossDescriptionProvided={}, reportedByProvided={})",
                request.lossDate() != null, request.lossLocation() != null,
                request.lossDescription() != null, request.reportedBy() != null);
        ClaimResponse claim = claimService.create(request);
        log.info("Created claim {}", claim.id());
        return ResponseEntity.status(HttpStatus.CREATED).body(claim);
    }

    @GetMapping
    public PageResponse<ClaimResponse> list(@RequestParam(required = false) ClaimStatus status,
                                            @PageableDefault(size = 20, sort = "createdAt") Pageable pageable) {
        return PageResponse.of(claimService.list(status, pageable), c -> c);
    }

    @GetMapping("/{id}")
    public ClaimResponse get(@PathVariable UUID id) {
        return claimService.get(id);
    }

    @PatchMapping("/{id}")
    public ClaimResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateClaimRequest request) {
        log.info("Received claim update request for claim {} (lossDateProvided={}, lossLocationProvided={}, "
                        + "lossDescriptionProvided={}, reportedByProvided={})",
                id, request.lossDate() != null, request.lossLocation() != null,
                request.lossDescription() != null, request.reportedBy() != null);
        ClaimResponse claim = claimService.update(id, request);
        log.info("Updated claim {}", id);
        return claim;
    }

    @PostMapping(value = "/{id}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<UploadResponse> upload(@PathVariable UUID id,
                                                 @RequestPart("files") List<MultipartFile> files,
                                                 @RequestParam(required = false) String uploadedBy) {
        log.info("Received file upload request for claim {} with {} file(s)", id, files.size());
        UploadResponse upload = fileUploadService.upload(id, files, uploadedBy);
        long accepted = upload.results().stream().filter(result -> result.accepted()).count();
        log.info("Processed file upload for claim {}: {} accepted, {} rejected",
                id, accepted, upload.results().size() - accepted);
        return ResponseEntity.status(HttpStatus.CREATED).body(upload);
    }

    @PostMapping("/{id}/process")
    public ResponseEntity<ProcessResponse> process(@PathVariable UUID id) {
        log.info("Received processing request for claim {}", id);
        int queuedFiles = pipelineService.triggerClaim(id);
        log.info("Queued {} file(s) for processing for claim {}", queuedFiles, id);
        return ResponseEntity.accepted().body(new ProcessResponse(id, queuedFiles));
    }

    @GetMapping("/{id}/files")
    public PageResponse<ClaimFileResponse> listFiles(@PathVariable UUID id,
                                                     @PageableDefault(size = 50, sort = "uploadedAt") Pageable pageable) {
        return PageResponse.of(fileUploadService.listForClaim(id, pageable), f -> f);
    }

    @GetMapping("/{id}/findings")
    public PageResponse<DamageFindingResponse> listFindings(@PathVariable UUID id,
                                                            @PageableDefault(size = 50) Pageable pageable) {
        return PageResponse.of(claimDetailService.findings(id, pageable), f -> f);
    }

    @GetMapping("/{id}/documents")
    public PageResponse<DocumentExtractionResponse> listDocuments(@PathVariable UUID id,
                                                                   @PageableDefault(size = 50) Pageable pageable) {
        return PageResponse.of(claimDetailService.documents(id, pageable), d -> d);
    }

    @GetMapping("/{id}/fraud-signals")
    public PageResponse<FraudSignalResponse> listFraudSignals(@PathVariable UUID id,
                                                               @PageableDefault(size = 50) Pageable pageable) {
        return PageResponse.of(claimDetailService.fraudSignals(id, pageable), s -> s);
    }

    @GetMapping("/{id}/reports")
    public PageResponse<ClaimReportResponse> listReports(@PathVariable UUID id,
                                                         @PageableDefault(size = 20, sort = "version",
                                                                 direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.of(reportService.listForClaim(id, pageable), r -> r);
    }

    @GetMapping("/{id}/timeline")
    public List<ProcessingRunResponse> timeline(@PathVariable UUID id) {
        return claimDetailService.timeline(id);
    }
}
