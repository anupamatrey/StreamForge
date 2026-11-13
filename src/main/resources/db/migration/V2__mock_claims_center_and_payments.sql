SET search_path TO claims;

CREATE TABLE mock_claim_center_claim (
    id                              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    workbench_claim_id              uuid NOT NULL REFERENCES claim (id) ON DELETE CASCADE,
    report_id                       uuid NOT NULL REFERENCES claim_report (id) ON DELETE CASCADE,
    report_version                  int NOT NULL,
    idempotency_key                 text NOT NULL UNIQUE,
    external_claim_reference        text NOT NULL UNIQUE,
    status                          text NOT NULL
                                    CHECK (status IN ('REGISTERED', 'UNDER_REVIEW',
                                                      'SETTLEMENT_APPROVED', 'REJECTED',
                                                      'PAYMENT_PENDING', 'PAID')),
    policy_number                   text NOT NULL,
    customer_reference              text NOT NULL,
    loss_details                    text,
    business_line                   text NOT NULL CHECK (business_line IN ('AUTO', 'HOME')),
    report_narrative                text,
    relevant_findings               jsonb NOT NULL DEFAULT '{}'::jsonb,
    document_summaries              jsonb NOT NULL DEFAULT '{}'::jsonb,
    supporting_document_references  jsonb NOT NULL DEFAULT '{}'::jsonb,
    approved_report                 jsonb NOT NULL DEFAULT '{}'::jsonb,
    settlement_amount               numeric(12,2),
    settlement_currency             char(3),
    settlement_adjuster_id          text,
    settlement_comment              text,
    rejection_reason                text,
    payment_reference               text,
    payment_status                  text CHECK (payment_status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    latest_error                    text,
    created_at                      timestamptz NOT NULL DEFAULT now(),
    updated_at                      timestamptz NOT NULL DEFAULT now(),
    UNIQUE (workbench_claim_id, report_version)
);
CREATE INDEX idx_mock_claim_center_workbench ON mock_claim_center_claim (workbench_claim_id);
CREATE INDEX idx_mock_claim_center_status ON mock_claim_center_claim (status);

CREATE TABLE mock_payment (
    id                          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_reference           text NOT NULL UNIQUE,
    external_claim_reference    text NOT NULL REFERENCES mock_claim_center_claim (external_claim_reference),
    customer_reference          text NOT NULL,
    amount                      numeric(12,2) NOT NULL CHECK (amount > 0),
    currency                    char(3) NOT NULL,
    idempotency_key             text NOT NULL UNIQUE,
    status                      text NOT NULL CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    dummy_payment_token         text NOT NULL,
    last_error                  text,
    created_at                  timestamptz NOT NULL DEFAULT now(),
    updated_at                  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_mock_payment_external_claim ON mock_payment (external_claim_reference);
CREATE INDEX idx_mock_payment_status ON mock_payment (status);

CREATE TABLE mock_audit_record (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_type         text NOT NULL,
    entity_reference    text NOT NULL,
    action              text NOT NULL,
    details             jsonb NOT NULL DEFAULT '{}'::jsonb,
    created_at          timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_mock_audit_entity ON mock_audit_record (entity_type, entity_reference, created_at);
