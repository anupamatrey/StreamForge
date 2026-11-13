-- =====================================================================
-- Auto Claims Intelligent Processing - PostgreSQL schema (v1)
-- Requires PostgreSQL 13+ (gen_random_uuid() is built in)
-- Images and documents are stored in object storage (S3/Azure Blob/
-- local disk for dev). The DB keeps only metadata + storage_key.
-- =====================================================================

CREATE SCHEMA IF NOT EXISTS claims;
SET search_path TO claims;

-- ---------------------------------------------------------------------
-- 1. CLAIM: one row per claim opened in your system
-- ---------------------------------------------------------------------
CREATE TABLE claim (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    claim_number        text NOT NULL UNIQUE,
    policy_number       text NOT NULL,
    line_of_business    text NOT NULL DEFAULT 'AUTO'
                        CHECK (line_of_business IN ('AUTO', 'HOME')),
    loss_date           timestamptz,
    loss_location       text,
    loss_description    text,                 -- customer's own words
    reported_by         text,
    status              text NOT NULL DEFAULT 'OPEN'
                        CHECK (status IN ('OPEN', 'AWAITING_CUSTOMER', 'PROCESSING',
                                          'PENDING_REVIEW', 'REPORT_READY',
                                          'SENT_TO_CLAIM_SYSTEM', 'CLOSED', 'FAILED')),
    external_claim_id   text,                 -- id in the core claim system
    created_at          timestamptz NOT NULL DEFAULT now(),
    updated_at          timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_claim_status ON claim (status);
CREATE INDEX idx_claim_policy ON claim (policy_number);

-- ---------------------------------------------------------------------
-- 2. CLAIM_VEHICLE: insured vehicle (and third-party vehicles)
-- ---------------------------------------------------------------------
CREATE TABLE claim_vehicle (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    claim_id        uuid NOT NULL REFERENCES claim (id) ON DELETE CASCADE,
    role            text NOT NULL DEFAULT 'INSURED'
                    CHECK (role IN ('INSURED', 'THIRD_PARTY')),
    vin             text,
    plate_number    text,
    plate_region    text,
    make            text,
    model           text,
    model_year      int,
    color           text,
    odometer_km     int,
    source          text NOT NULL DEFAULT 'CUSTOMER'
                    CHECK (source IN ('CUSTOMER', 'POLICY', 'IMAGE_OCR', 'DOCUMENT')),
    verified        boolean NOT NULL DEFAULT false,
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_vehicle_claim ON claim_vehicle (claim_id);
CREATE INDEX idx_vehicle_vin ON claim_vehicle (vin);

-- ---------------------------------------------------------------------
-- 3. CLAIM_FILE: every upload (photos AND documents)
-- ---------------------------------------------------------------------
CREATE TABLE claim_file (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    claim_id            uuid NOT NULL REFERENCES claim (id) ON DELETE CASCADE,
    file_kind           text NOT NULL CHECK (file_kind IN ('IMAGE', 'DOCUMENT')),
    doc_type            text CHECK (doc_type IN ('POLICE_REPORT', 'REPAIR_ESTIMATE',
                                                  'INVOICE', 'DRIVER_LICENSE',
                                                  'REGISTRATION', 'OTHER', 'UNKNOWN')),
    doc_type_confidence numeric(4,3),
    original_filename   text NOT NULL,
    mime_type           text NOT NULL,
    size_bytes          bigint NOT NULL,
    sha256              char(64) NOT NULL,    -- exact duplicate detection
    storage_key         text NOT NULL,        -- path/key in object storage
    status              text NOT NULL DEFAULT 'UPLOADED'
                        CHECK (status IN ('UPLOADED', 'REJECTED', 'QUEUED', 'PROCESSING',
                                          'PROCESSED', 'NEEDS_REVIEW', 'FAILED')),
    rejection_reason    text,
    uploaded_by         text,
    uploaded_at         timestamptz NOT NULL DEFAULT now(),
    UNIQUE (claim_id, sha256)
);
CREATE INDEX idx_file_claim ON claim_file (claim_id);
CREATE INDEX idx_file_status ON claim_file (status);
CREATE INDEX idx_file_sha ON claim_file (sha256);

-- ---------------------------------------------------------------------
-- 4. PROCESSING_RUN: audit trail of every pipeline stage execution
--    (which model, which prompt version, what happened)
-- ---------------------------------------------------------------------
CREATE TABLE processing_run (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    claim_id        uuid NOT NULL REFERENCES claim (id) ON DELETE CASCADE,
    file_id         uuid REFERENCES claim_file (id) ON DELETE CASCADE,
    stage           text NOT NULL
                    CHECK (stage IN ('QUALITY_CHECK', 'IMAGE_ANALYSIS', 'DOC_CLASSIFY',
                                     'TEXT_EXTRACT', 'FIELD_EXTRACT', 'VALIDATION',
                                     'FRAUD_CHECK', 'REPORT_GENERATION', 'CLAIM_SYSTEM_PUSH')),
    model_provider  text,                     -- e.g. openrouter, anthropic, local
    model_name      text,
    prompt_version  text,
    status          text NOT NULL DEFAULT 'RUNNING'
                    CHECK (status IN ('RUNNING', 'SUCCEEDED', 'FAILED')),
    error_message   text,
    usage           jsonb,                    -- tokens, latency, cost
    started_at      timestamptz NOT NULL DEFAULT now(),
    finished_at     timestamptz
);
CREATE INDEX idx_run_claim ON processing_run (claim_id);
CREATE INDEX idx_run_file ON processing_run (file_id);

-- ---------------------------------------------------------------------
-- 5. IMAGE_ANALYSIS: per-photo quality, shot type, EXIF, hashes
-- ---------------------------------------------------------------------
CREATE TABLE image_analysis (
    file_id         uuid PRIMARY KEY REFERENCES claim_file (id) ON DELETE CASCADE,
    run_id          uuid REFERENCES processing_run (id),
    width_px        int,
    height_px       int,
    quality_score   numeric(4,3),             -- 0..1
    is_usable       boolean,
    quality_issues  jsonb,                    -- e.g. ["blurry","too_dark"]
    shot_type       text
                    CHECK (shot_type IN ('FRONT', 'REAR', 'LEFT', 'RIGHT',
                                         'FRONT_LEFT', 'FRONT_RIGHT', 'REAR_LEFT',
                                         'REAR_RIGHT', 'CLOSEUP_DAMAGE', 'VIN',
                                         'ODOMETER', 'PLATE', 'INTERIOR',
                                         'SCENE', 'OTHER')),
    capture_time    timestamptz,              -- from EXIF
    gps_lat         numeric(9,6),
    gps_lon         numeric(9,6),
    exif            jsonb,
    perceptual_hash text,                     -- near-duplicate / reused photo detection
    ai_generated_score numeric(4,3),
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_img_phash ON image_analysis (perceptual_hash);

-- ---------------------------------------------------------------------
-- 6. DAMAGE_FINDING: each damaged part found in a photo
-- ---------------------------------------------------------------------
CREATE TABLE damage_finding (
    id                      uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    claim_id                uuid NOT NULL REFERENCES claim (id) ON DELETE CASCADE,
    file_id                 uuid NOT NULL REFERENCES claim_file (id) ON DELETE CASCADE,
    vehicle_id              uuid REFERENCES claim_vehicle (id),
    run_id                  uuid REFERENCES processing_run (id),
    part                    text NOT NULL,    -- front_bumper, hood, left_door ...
    zone                    text,             -- front, rear, left, right, roof
    damage_type             text NOT NULL
                            CHECK (damage_type IN ('DENT', 'SCRATCH', 'CRACK', 'SHATTER',
                                                    'BROKEN', 'MISSING', 'DEFORMED',
                                                    'PAINT_DAMAGE', 'OTHER')),
    severity                text NOT NULL
                            CHECK (severity IN ('MINOR', 'MODERATE', 'SEVERE', 'TOTAL')),
    confidence              numeric(4,3) NOT NULL,
    bbox                    jsonb,            -- {x,y,w,h} normalized 0..1
    description             text,
    pre_existing_suspected  boolean NOT NULL DEFAULT false,
    review_status           text NOT NULL DEFAULT 'PENDING'
                            CHECK (review_status IN ('PENDING', 'CONFIRMED',
                                                      'CORRECTED', 'REJECTED')),
    created_at              timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_finding_claim ON damage_finding (claim_id);
CREATE INDEX idx_finding_file ON damage_finding (file_id);

-- ---------------------------------------------------------------------
-- 7. DOCUMENT_EXTRACTION: text + status for each uploaded document
-- ---------------------------------------------------------------------
CREATE TABLE document_extraction (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    file_id             uuid NOT NULL UNIQUE REFERENCES claim_file (id) ON DELETE CASCADE,
    run_id              uuid REFERENCES processing_run (id),
    page_count          int,
    ocr_used            boolean NOT NULL DEFAULT false,
    full_text           text,
    language            text,
    validation_status   text NOT NULL DEFAULT 'PENDING'
                        CHECK (validation_status IN ('PENDING', 'PASSED',
                                                      'FAILED', 'NEEDS_REVIEW')),
    created_at          timestamptz NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------------
-- 8. EXTRACTED_FIELD: one row per field pulled from a document
--    (kept as rows, not JSON, so each value has its own confidence,
--     source page and review status)
-- ---------------------------------------------------------------------
CREATE TABLE extracted_field (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id         uuid NOT NULL REFERENCES document_extraction (id) ON DELETE CASCADE,
    field_name          text NOT NULL,        -- report_number, officer_name, loss_date ...
    raw_value           text,
    normalized_value    text,                 -- ISO date, canonical amount, etc.
    confidence          numeric(4,3),
    page_number         int,
    bbox                jsonb,
    validation_status   text NOT NULL DEFAULT 'PENDING'
                        CHECK (validation_status IN ('PENDING', 'VALID', 'INVALID', 'MISSING')),
    review_status       text NOT NULL DEFAULT 'PENDING'
                        CHECK (review_status IN ('PENDING', 'CONFIRMED', 'CORRECTED')),
    corrected_value     text,
    created_at          timestamptz NOT NULL DEFAULT now(),
    UNIQUE (document_id, field_name)
);
CREATE INDEX idx_field_doc ON extracted_field (document_id);

-- ---------------------------------------------------------------------
-- 9. FRAUD_SIGNAL: any red flag raised during analysis
-- ---------------------------------------------------------------------
CREATE TABLE fraud_signal (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    claim_id        uuid NOT NULL REFERENCES claim (id) ON DELETE CASCADE,
    file_id         uuid REFERENCES claim_file (id) ON DELETE CASCADE,
    signal_type     text NOT NULL
                    CHECK (signal_type IN ('DUPLICATE_IMAGE', 'EXIF_DATE_MISMATCH',
                                           'EXIF_LOCATION_MISMATCH', 'EDITED_IMAGE',
                                           'AI_GENERATED_IMAGE', 'PRE_EXISTING_DAMAGE',
                                           'STORY_MISMATCH', 'VIN_MISMATCH',
                                           'DOCUMENT_INCONSISTENCY', 'OTHER')),
    score           numeric(4,3) NOT NULL,    -- 0..1 severity
    details         jsonb,
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_fraud_claim ON fraud_signal (claim_id);

-- ---------------------------------------------------------------------
-- 10. CLAIM_REPORT: the generated report (versioned)
-- ---------------------------------------------------------------------
CREATE TABLE claim_report (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    claim_id            uuid NOT NULL REFERENCES claim (id) ON DELETE CASCADE,
    version             int NOT NULL,
    run_id              uuid REFERENCES processing_run (id),
    status              text NOT NULL DEFAULT 'DRAFT'
                        CHECK (status IN ('DRAFT', 'PENDING_REVIEW', 'APPROVED',
                                          'SENT', 'SUPERSEDED')),
    narrative           text,                 -- human-readable summary
    report_json         jsonb NOT NULL,       -- full structured report
    overall_confidence  numeric(4,3),
    triage_category     text
                        CHECK (triage_category IN ('FAST_TRACK', 'STANDARD',
                                                    'COMPLEX', 'SIU_REVIEW')),
    estimated_cost_min  numeric(12,2),
    estimated_cost_max  numeric(12,2),
    total_loss_likely   boolean,
    created_at          timestamptz NOT NULL DEFAULT now(),
    UNIQUE (claim_id, version)
);

-- ---------------------------------------------------------------------
-- 11. REVIEW_TASK: items that need a human (low confidence, failures)
-- ---------------------------------------------------------------------
CREATE TABLE review_task (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    claim_id        uuid NOT NULL REFERENCES claim (id) ON DELETE CASCADE,
    report_id       uuid REFERENCES claim_report (id) ON DELETE CASCADE,
    file_id         uuid REFERENCES claim_file (id) ON DELETE CASCADE,
    task_type       text NOT NULL
                    CHECK (task_type IN ('LOW_CONFIDENCE', 'POOR_IMAGE_QUALITY',
                                         'VALIDATION_FAILED', 'FRAUD_REVIEW',
                                         'REPORT_APPROVAL')),
    reason          text,
    status          text NOT NULL DEFAULT 'OPEN'
                    CHECK (status IN ('OPEN', 'IN_PROGRESS', 'DONE')),
    assigned_to     text,
    created_at      timestamptz NOT NULL DEFAULT now(),
    completed_at    timestamptz
);
CREATE INDEX idx_task_status ON review_task (status);

-- ---------------------------------------------------------------------
-- 12. ADJUSTER_FEEDBACK: corrections, used to measure/improve accuracy
-- ---------------------------------------------------------------------
CREATE TABLE adjuster_feedback (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    report_id       uuid NOT NULL REFERENCES claim_report (id) ON DELETE CASCADE,
    finding_id      uuid REFERENCES damage_finding (id) ON DELETE SET NULL,
    field_id        uuid REFERENCES extracted_field (id) ON DELETE SET NULL,
    adjuster_id     text NOT NULL,
    action          text NOT NULL CHECK (action IN ('CONFIRM', 'CORRECT', 'REJECT')),
    original_value  jsonb,
    corrected_value jsonb,
    comment         text,
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_feedback_report ON adjuster_feedback (report_id);

-- ---------------------------------------------------------------------
-- 13. OUTBOX_EVENT: reliable, idempotent push to the claim system
-- ---------------------------------------------------------------------
CREATE TABLE outbox_event (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    claim_id            uuid NOT NULL REFERENCES claim (id) ON DELETE CASCADE,
    report_id           uuid REFERENCES claim_report (id) ON DELETE CASCADE,
    event_type          text NOT NULL,        -- e.g. CLAIM_REPORT_READY
    payload             jsonb NOT NULL,
    idempotency_key     text NOT NULL UNIQUE, -- claim_id + report version
    status              text NOT NULL DEFAULT 'PENDING'
                        CHECK (status IN ('PENDING', 'SENT', 'FAILED')),
    attempts            int NOT NULL DEFAULT 0,
    last_error          text,
    next_attempt_at     timestamptz NOT NULL DEFAULT now(),
    created_at          timestamptz NOT NULL DEFAULT now(),
    sent_at             timestamptz
);
CREATE INDEX idx_outbox_pending ON outbox_event (status, next_attempt_at);
