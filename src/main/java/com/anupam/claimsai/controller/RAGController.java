package com.anupam.claimsai.controller;

import com.anupam.rag.RagAnswerEngine;
import com.anupam.rag.RagException;
import com.anupam.rag.dto.AskRequest;
import com.anupam.rag.dto.AskResponse;
import com.anupam.rag.dto.SearchRequest;
import com.anupam.rag.QdrantService;
import com.anupam.rag.SearchResponse;
import io.qdrant.client.QdrantClient;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ExecutionException;

@RestController
public class RAGController {
    private static final Logger LOG = LoggerFactory.getLogger(RAGController.class);
    private final QdrantService service;
    private final QdrantClient client;
    private final RagAnswerEngine answerEngine;

    public RAGController(QdrantService service, QdrantClient client, RagAnswerEngine answerEngine) {
        this.service = service;
        this.client = client;
        this.answerEngine = answerEngine;
    }

    @GetMapping("/api/search")
    public SearchResponse search(@RequestParam("query") String query,
            @RequestParam(value = "limit", defaultValue = "5") int limit) {
        return search(new SearchRequest(query, limit));
    }

    /**
     * POST /api/populate?default=true loads the built-in menu items.
     * Otherwise a PDF/Word file must be uploaded as multipart "file"; it is split into chunkSize-character chunks.
     * Re-uploading a file replaces its previous chunks (matched by filename). Existing chunks stay searchable
     * but lack document_id and page metadata until the document is re-uploaded.
     */
    @PostMapping("/api/populate")
    public Map<String, Object> populate(
            @RequestParam(value = "default", defaultValue = "false") boolean useDefault,
            @RequestParam(value = "chunkSize", defaultValue = "500") int chunkSize,
            @RequestParam(value = "file", required = false) MultipartFile file) {
        try {
            LOG.info("Populate request: default={}, chunkSize={}, file={}", useDefault, chunkSize,
                    file == null ? null : file.getOriginalFilename());
            if (useDefault) {
                return Map.of("source", "default", "upserted", service.populateItems(client));
            }
            if (file == null || file.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Pass default=true or upload a PDF/Word document as 'file'");
            }
            if (chunkSize < 50 || chunkSize > 10000) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "chunkSize must be between 50 and 10000");
            }
            String name = file.getOriginalFilename();
            int count = service.populateDocument(client, name, file.getBytes(), chunkSize);
            return Map.of("source", String.valueOf(name), "chunkSize", chunkSize, "upserted", count);
        } catch (IllegalArgumentException e) {
            LOG.warn("Populate rejected: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        } catch (IOException e) {
            LOG.error("Unable to read document", e);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to read document", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOG.error("Populate was interrupted", e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Populate interrupted", e);
        } catch (ExecutionException e) {
            LOG.error("Qdrant populate failed", e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Qdrant populate failed", e);
        }
    }

    /**
     * POST /api/ask returns a cited answer grounded in the uploaded policy documents.
     * Limit defaults to 5 and is bounded to 1-10. Returns 503 if generation fails; never raw chunks.
     */
    @Operation(summary = "Ask a grounded question about uploaded policy documents",
            description = "Retrieves policy chunks from Qdrant, synthesizes a cited answer with the configured LLM, "
                    + "and returns the supporting sources. Sources are omitted when evidence is insufficient.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Answer with citations"),
            @ApiResponse(responseCode = "400", description = "Blank or over-long question"),
            @ApiResponse(responseCode = "503", description = "Retrieval or LLM generation failed")
    })
    @PostMapping("/api/ask")
    public AskResponse ask(@RequestBody AskRequest request) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Request body is required");
        }
        LOG.info("Ask request: question=\"{}\", limit={}", request.question(), request.limit());
        try {
            return answerEngine.answer(request.question(), request.limit());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage(), e);
        } catch (RagException e) {
            LOG.error("Ask failed: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage(), e);
        }
    }

    private SearchResponse search(SearchRequest request) {
        LOG.info("Search question: \"{}\" (limit={})", request.query(), request.limit());
        if (request.query().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "query must not be blank");
        }
        if (request.limit() < 1 || request.limit() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limit must be between 1 and 100");
        }
        try {
            return service.search(client, request.query(), request.limit());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOG.error("Search was interrupted", e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Search interrupted", e);
        } catch (ExecutionException e) {
            LOG.error("Qdrant search failed", e);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Qdrant search failed", e);
        }
    }
}
