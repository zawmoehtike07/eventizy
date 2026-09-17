package com.eventizy.model;

import com.google.errorprone.annotations.InlineMeValidationDisabled;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "inventory_units")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
public class InventoryUnit {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Column(nullable = false)
    private int name;

    @Column(nullable = false)
    private int totalCapacity;

    @Column(nullable = false)
    private int availableCapacity;

    @Version
    private Long version;
}
