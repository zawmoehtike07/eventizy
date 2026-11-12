package com.eventizy.outbox;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Transactional outbox table.
 *
 * An OutboxEvent row is written in the SAME database transaction as the Booking row.
 * This guarantees that if the booking commits, the event record also commits — eliminating
 * the "dual write" problem (DB committed but Kafka publish failed).
 *
 * The OutboxRelayScheduler polls PENDING rows and publishes them to Kafka asynchronously.
 */
@Entity
@Table(name = "outbox_events", indexes = {
        @Index(name = "idx_outbox_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** The ID of the aggregate that generated this event (e.g., bookingId). */
    @Column(nullable = false)
    private String aggregateId;

    /** The Kafka topic this event should be published to (e.g., "booking.confirmed"). */
    @Column(nullable = false)
    private String eventType;

    /** JSON-serialized event payload. */
    @Column(columnDefinition = "text", nullable = false)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OutboxStatus status;

    @CreationTimestamp
    @Column(updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime sentAt;
}
