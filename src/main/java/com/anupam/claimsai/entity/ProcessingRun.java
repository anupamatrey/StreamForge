package com.anupam.claimsai.entity;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "processing_run")
@Getter
@Setter
@NoArgsConstructor
public class ProcessingRun {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID claimId;

    private UUID fileId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProcessingStage stage;

    private String modelProvider;
    private String modelName;
    private String promptVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RunStatus status = RunStatus.RUNNING;

    private String errorMessage;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "usage", columnDefinition = "jsonb")
    private Map<String, Object> usage;

    @Column(nullable = false, updatable = false)
    private Instant startedAt = Instant.now();

    private Instant finishedAt;
}
