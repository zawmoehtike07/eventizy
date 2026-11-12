package com.eventizy.repository;

import com.eventizy.model.TicketType;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TicketTypeRepository extends JpaRepository<TicketType, UUID> {

    /**
     * Pessimistic write lock (SELECT … FOR UPDATE).
     * Any concurrent transaction requesting this row will block until the current one commits.
     * This is the central concurrency-safety mechanism for the booking flow.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TicketType t WHERE t.id = :id")
    Optional<TicketType> findByIdForUpdate(UUID id);

    /** Find all ticket types for a given event (used by public GET and admin list). */
    List<TicketType> findByEventId(UUID eventId);
}