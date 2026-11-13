package com.anupam.claimsai.pipeline;

import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.anupam.claimsai.config.PipelineProperties;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;

@Service
public class InMemoryQueueService implements QueueService {

    private final ThreadPoolExecutor executor;
    private final FileProcessingService processor;

    public InMemoryQueueService(PipelineProperties props, FileProcessingService processor) {
        this.processor = processor;
        AtomicInteger counter = new AtomicInteger();
        this.executor = new ThreadPoolExecutor(props.corePoolSize(), props.maxPoolSize(), 60, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(props.queueCapacity()), runnable -> {
                    Thread t = new Thread(runnable, "claims-worker-" + counter.incrementAndGet());
                    t.setDaemon(true);
                    return t;
                }, new ThreadPoolExecutor.AbortPolicy());
    }

    @Override
    public void enqueue(UUID fileId) {
        try {
            executor.execute(() -> processor.process(fileId));
        } catch (RejectedExecutionException e) {
            throw new QueueFullException("Processing queue is full", e);
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}
