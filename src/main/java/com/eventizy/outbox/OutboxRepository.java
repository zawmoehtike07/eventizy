package com.eventizy.outbox;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    /** Returns all outbox events with the given status, ordered by creation time for FIFO delivery. */
    List<OutboxEvent> findByStatusOrderByCreatedAtAsc(OutboxStatus status);
}
