package com.anupam.claimsai.ai.llm;

import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.require;
import static com.anupam.claimsai.ai.llm.InvalidAiResponseException.requireConfidence;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.anupam.claimsai.ai.FieldExtractor;
import com.anupam.claimsai.ai.FieldResult;
import com.anupam.claimsai.config.ClaimsAiProperties;
import com.anupam.claimsai.document.DocumentFields;
import com.anupam.claimsai.entity.DocType;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!stub")
public class LlmFieldExtractor extends OpenRouterComponent implements FieldExtractor {

    record Item(String name, String value, Double confidence, Integer page) {
    }

    record Payload(List<Item> fields) {
    }

    private final StructuredLlmService llm;

    public LlmFieldExtractor(StructuredLlmService llm, ClaimsAiProperties props) {
        super(props);
        this.llm = llm;
    }

    @Override
    public List<FieldResult> extract(String text, DocType docType) {
        List<String> expected = DocumentFields.expected(docType);
        Payload p = llm.call("field-extract", PROMPT_VERSION,
                Map.of("doc_type", docType.name(), "fields", String.join(", ", expected), "text", llm.clip(text)),
                List.of(), Payload.class, v -> {
                    require(v.fields() != null, "fields must be an array");
                    for (Item item : v.fields()) {
                        require(item != null && item.name() != null, "every field needs a name");
                        requireConfidence(item.confidence(), "confidence of field " + item.name());
                    }
                });
        List<FieldResult> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Item item : p.fields()) {
            String name = item.name().strip();
            boolean usable = expected.contains(name) && item.value() != null && !item.value().isBlank();
            if (usable && seen.add(name)) {
                out.add(new FieldResult(name, item.value().strip(), item.confidence(), item.page()));
            }
        }
        return out;
    }
}
