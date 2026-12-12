package com.ebanking.credit_service.repositories;

import com.ebanking.credit_service.entities.CreditRequest;
import com.ebanking.credit_service.entities.CreditRequest.Status;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CreditRequestRepository extends JpaRepository<CreditRequest, Long> {

    Optional<CreditRequest> findByReference(String reference);

    List<CreditRequest> findByCustomerIdOrderByCreatedAtDesc(Long customerId);

    List<CreditRequest> findByStatusOrderByCreatedAtDesc(Status status);

    List<CreditRequest> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);
}
