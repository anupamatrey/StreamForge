package com.anupam.claimsai.ai.llm;

import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.require;
import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.requireConfidence;

import java.util.Map;

import com.anupam.claimsai.ai.DocumentClassification;
import com.anupam.claimsai.ai.DocumentClassifier;
import com.anupam.claimsai.config.ClaimsAiProperties;
import com.anupam.claimsai.entity.DocType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!stub")
public class LlmDocumentClassifier extends OpenRouterComponent implements DocumentClassifier {

    record Payload(DocType docType, Double confidence) {
    }

    private final StructuredLlmService llm;

    public LlmDocumentClassifier(StructuredLlmService llm, ClaimsAiProperties props) {
        super(props);
        this.llm = llm;
    }

    @Override
    public DocumentClassification classify(String text) {
        Payload p = llm.call("doc-classify", PROMPT_VERSION, Map.of("text", llm.clip(text)), java.util.List.of(),
                Payload.class, v -> {
                    require(v.docType() != null, "doc_type must be one of the allowed values");
                    requireConfidence(v.confidence(), "confidence");
                });
        return new DocumentClassification(p.docType(), p.confidence());
    }
}
