package com.eventizy.repository;

import com.eventizy.model.PurchaseLimitPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PurchaseLimitPolicyRepository extends JpaRepository<PurchaseLimitPolicy, UUID> {

    List<PurchaseLimitPolicy> findByTicketTypeId(UUID ticketTypeId);

    /**
     * Returns the active policy for a given ticket type at the given point in time.
     * "Active" means: effectiveFrom <= now AND effectiveTo >= now.
     * Returns the first match (policies should not overlap — enforce this at creation time).
     */
    @Query("""
            SELECT p FROM PurchaseLimitPolicy p
            WHERE p.ticketType.id = :ticketTypeId
              AND p.effectiveFrom <= :now
              AND p.effectiveTo >= :now
            """)
    Optional<PurchaseLimitPolicy> findActivePolicy(
            @Param("ticketTypeId") UUID ticketTypeId,
            @Param("now") LocalDateTime now
    );
}