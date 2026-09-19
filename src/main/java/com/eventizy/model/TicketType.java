package com.eventizy.model;

import jakarta.persistence.*;
import lombok.*;
import java.util.UUID;

@Entity
@Table(name = "ticket_types")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class TicketType {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Column(nullable = false)
    private String name; // "General Admission", "VIP"

    @Column(nullable = false)
    private int totalCapacity;

    @Column(nullable = false)
    private int remaining;

    // Note: no @Version here — we're using pessimistic locking (SELECT FOR UPDATE)
    // for this entity instead, since that's the concurrency strategy for Phase 1.
}