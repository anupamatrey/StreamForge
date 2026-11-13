package com.anupam.claimsai.mock.payments;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DummyPaymentRepository extends JpaRepository<DummyPayment, UUID> {

    Optional<DummyPayment> findByPaymentReference(String paymentReference);

    Optional<DummyPayment> findByIdempotencyKey(String idempotencyKey);

    Optional<DummyPayment> findByExternalClaimReference(String externalClaimReference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from DummyPayment p where p.paymentReference = :paymentReference")
    Optional<DummyPayment> findByPaymentReferenceForUpdate(@Param("paymentReference") String paymentReference);
}
