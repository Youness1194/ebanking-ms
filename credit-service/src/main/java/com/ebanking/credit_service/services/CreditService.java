package com.ebanking.credit_service.services;

import com.ebanking.credit_service.dtos.CreditRequestDTO;
import com.ebanking.credit_service.dtos.CreditStatsDTO;
import com.ebanking.credit_service.entities.CreditRequest;
import com.ebanking.credit_service.events.CreditEvent;
import com.ebanking.credit_service.entities.CreditRequest.Channel;
import com.ebanking.credit_service.entities.CreditRequest.Status;
import com.ebanking.credit_service.repositories.CreditRequestRepository;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.OptionalDouble;

// One class, no interface: there is a single implementation.
@Service
public class CreditService {

    private final CreditRequestRepository repository;
    private final ApplicationEventPublisher events;

    public CreditService(CreditRequestRepository repository, ApplicationEventPublisher events) {
        this.repository = repository;
        this.events = events;
    }

    @Transactional
    public CreditRequestDTO submit(Long customerId, BigDecimal amount, int durationMonths, Channel channel) {
        CreditRequest saved = repository.save(new CreditRequest(customerId, amount, durationMonths, channel));
        events.publishEvent(CreditEvent.of(CreditEvent.Type.SUBMITTED, saved));
        return CreditRequestDTO.from(saved);
    }

    @Transactional(readOnly = true)
    public List<CreditRequestDTO> mine(Long customerId) {
        return repository.findByCustomerIdOrderByCreatedAtDesc(customerId)
                .stream().map(CreditRequestDTO::from).toList();
    }

    @Transactional(readOnly = true)
    public CreditRequestDTO get(String reference) {
        return CreditRequestDTO.from(find(reference));
    }

    @Transactional(readOnly = true)
    public List<CreditRequestDTO> list(Status status) {
        List<CreditRequest> rows = status == null
                ? repository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"))
                : repository.findByStatusOrderByCreatedAtDesc(status);
        return rows.stream().map(CreditRequestDTO::from).toList();
    }

    @Transactional
    public CreditRequestDTO decide(String reference, boolean approved, String reason, String advisor) {
        CreditRequest request = find(reference);
        request.decide(approved, reason, advisor);
        CreditRequest saved = repository.save(request);
        events.publishEvent(CreditEvent.of(CreditEvent.Type.DECIDED, saved));
        return CreditRequestDTO.from(saved);
    }

    // ponytail: loads the period's rows and counts in memory, fine for thousands; move to GROUP BY if it grows.
    @Transactional(readOnly = true)
    public CreditStatsDTO stats(LocalDate from, LocalDate to) {
        Instant start = from == null ? Instant.EPOCH : from.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = to == null
                ? Instant.now().plus(1, ChronoUnit.DAYS)
                : to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        List<CreditRequest> rows = repository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(start, end);

        OptionalDouble averageSeconds = rows.stream()
                .filter(r -> r.getDecidedAt() != null)
                .mapToLong(r -> Duration.between(r.getCreatedAt(), r.getDecidedAt()).toSeconds())
                .average();
        Double averageHours = averageSeconds.isPresent() ? averageSeconds.getAsDouble() / 3600.0 : null;

        return new CreditStatsDTO(
                rows.stream().filter(r -> r.getStatus() == Status.PENDING).count(),
                rows.stream().filter(r -> r.getStatus() == Status.APPROVED).count(),
                rows.stream().filter(r -> r.getStatus() == Status.REJECTED).count(),
                averageHours);
    }

    private CreditRequest find(String reference) {
        return repository.findByReference(reference)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Credit request not found"));
    }
}
