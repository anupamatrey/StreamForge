ALTER TABLE review_task DROP CONSTRAINT review_task_task_type_check;
ALTER TABLE review_task ADD CONSTRAINT review_task_task_type_check
    CHECK (task_type IN ('LOW_CONFIDENCE', 'POOR_IMAGE_QUALITY',
                         'VALIDATION_FAILED', 'FRAUD_REVIEW',
                         'REPORT_APPROVAL', 'RECONCILIATION'));
