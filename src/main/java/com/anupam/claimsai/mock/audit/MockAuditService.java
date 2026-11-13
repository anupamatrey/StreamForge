package com.anupam.claimsai.mock.audit;

import java.util.Map;

import org.springframework.stereotype.Service;

@Service
public class MockAuditService {

    private final MockAuditRepository records;

    public MockAuditService(MockAuditRepository records) {
        this.records = records;
    }

    public void record(String entityType, String entityReference, String action, Map<String, Object> details) {
        MockAuditRecord record = new MockAuditRecord();
        record.setEntityType(entityType);
        record.setEntityReference(entityReference);
        record.setAction(action);
        record.setDetails(details == null ? Map.of() : details);
        records.save(record);
    }
}
