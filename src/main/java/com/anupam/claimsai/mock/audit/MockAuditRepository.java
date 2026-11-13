package com.anupam.claimsai.mock.audit;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MockAuditRepository extends JpaRepository<MockAuditRecord, UUID> {
}
