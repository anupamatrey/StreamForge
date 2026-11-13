package com.anupam.claimsai.pipeline;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import com.anupam.claimsai.ai.AiComponent;
import com.anupam.claimsai.ai.llm.AiUsageContext;
import com.anupam.claimsai.ai.llm.AiUsageContext.Usage;
import com.anupam.claimsai.entity.ProcessingRun;
import com.anupam.claimsai.entity.ProcessingStage;
import com.anupam.claimsai.entity.RunStatus;
import com.anupam.claimsai.repository.ProcessingRunRepository;
import org.springframework.stereotype.Component;

/** Wraps every AI/local step so it leaves a processing_run row, whatever the outcome. */
@Component
public class AiCallRecorder {

    private static final int MAX_ERROR_LENGTH = 500;

    private final ProcessingRunRepository runs;

    public AiCallRecorder(ProcessingRunRepository runs) {
        this.runs = runs;
    }

    public <T> Recorded<T> record(UUID claimId, UUID fileId, ProcessingStage stage, AiComponent component,
                                  Supplier<T> call) {
        ProcessingRun run = new ProcessingRun();
        run.setClaimId(claimId);
        run.setFileId(fileId);
        run.setStage(stage);
        run.setModelProvider(component.provider());
        run.setModelName(component.modelName());
        run.setPromptVersion(component.promptVersion());
        run = runs.save(run);
        AiUsageContext.reset();
        long started = System.nanoTime();
        try {
            T value = call.get();
            run.setStatus(RunStatus.SUCCEEDED);
            finish(run, started);
            return new Recorded<>(value, run.getId());
        } catch (RuntimeException e) {
            run.setStatus(RunStatus.FAILED);
            run.setErrorMessage(describe(e));
            finish(run, started);
            throw e;
        }
    }

    private void finish(ProcessingRun run, long startedNanos) {
        Usage usage = AiUsageContext.drain();
        Map<String, Object> map = usage == null ? new LinkedHashMap<>() : usage.toMap();
        map.put("latency_ms", (System.nanoTime() - startedNanos) / 1_000_000);
        run.setUsage(map);
        if (usage != null && usage.model() != null) {
            run.setModelName(usage.model());
        }
        run.setFinishedAt(Instant.now());
        runs.save(run);
    }

    // Exception messages can echo model output, so only a truncated message is stored.
    private static String describe(Throwable e) {
        String text = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage());
        return text.length() > MAX_ERROR_LENGTH ? text.substring(0, MAX_ERROR_LENGTH) : text;
    }

    public record Recorded<T>(T value, UUID runId) {
    }
}
