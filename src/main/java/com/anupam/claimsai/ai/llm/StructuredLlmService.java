package com.anupam.claimsai.ai.llm;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.anupam.claimsai.ai.AiException;
import com.anupam.claimsai.ai.AiImage;
import com.anupam.claimsai.config.ClaimsAiProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Runs a versioned prompt, parses the strict-JSON reply into a DTO and validates it. On a parse or validation
 * failure the model gets exactly one "fix your JSON" follow-up; after that an {@link AiException} is thrown and the
 * caller marks the item NEEDS_REVIEW. Prompts, images and replies are never logged.
 */
@Component
@Profile("!stub")
public class StructuredLlmService {

    private static final Logger log = LoggerFactory.getLogger(StructuredLlmService.class);
    private static final String SYSTEM_PROMPT_VERSION = "v1";

    private final LlmClient client;
    private final PromptTemplates prompts;
    private final ImageDataUrls imageUrls;
    private final ClaimsAiProperties props;

    public StructuredLlmService(LlmClient client, PromptTemplates prompts, ImageDataUrls imageUrls,
                                ClaimsAiProperties props) {
        this.client = client;
        this.prompts = prompts;
        this.imageUrls = imageUrls;
        this.props = props;
    }

    public <T> T call(String prompt, String version, Map<String, String> variables, List<AiImage> images,
                      Class<T> type, Consumer<T> validator) {
        List<LlmMessage> messages = new ArrayList<>();
        messages.add(LlmMessage.system(prompts.render("system", SYSTEM_PROMPT_VERSION, Map.of())));
        messages.add(LlmMessage.user(prompts.render(prompt, version, variables),
                images.stream().map(imageUrls::toDataUrl).toList()));

        LlmResponse first = chat(messages);
        try {
            return parseAndValidate(first.content(), type, validator);
        } catch (InvalidAiResponseException e) {
            log.warn("Model reply for prompt {} was invalid; asking for a fix", prompt);
            messages.add(LlmMessage.assistant(first.content()));
            messages.add(LlmMessage.user("Your previous reply was rejected: " + e.getMessage()
                    + ". Reply again with ONLY the corrected JSON object, no other text."));
            LlmResponse second = chat(messages);
            try {
                return parseAndValidate(second.content(), type, validator);
            } catch (InvalidAiResponseException again) {
                throw new AiException("Model did not return valid JSON after one repair attempt: "
                        + again.getMessage());
            }
        }
    }

    /** Truncates untrusted document text before it is placed into a prompt. */
    public String clip(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > props.maxInputChars() ? text.substring(0, props.maxInputChars()) : text;
    }

    private LlmResponse chat(List<LlmMessage> messages) {
        LlmResponse response = client.chat(messages);
        AiUsageContext.add(response);
        return response;
    }

    private static <T> T parseAndValidate(String raw, Class<T> type, Consumer<T> validator) {
        T value = JsonResponseParser.parse(raw, type);
        validator.accept(value);
        return value;
    }
}
