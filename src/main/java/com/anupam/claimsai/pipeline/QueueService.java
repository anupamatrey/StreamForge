package com.anupam.claimsai.pipeline;

import java.util.UUID;

/** Hands file ids to workers. The in-memory implementation can be replaced by Kafka/RabbitMQ. */
public interface QueueService {

    /** @throws QueueFullException when the queue cannot accept more work. */
    void enqueue(UUID fileId);
}
