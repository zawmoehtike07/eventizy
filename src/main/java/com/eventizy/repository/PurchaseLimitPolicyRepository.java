package com.eventizy.repository;

import com.eventizy.model.PurchaseLimitPolicy;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface PurchaseLimitPolicyRepository extends JpaRepository<PurchaseLimitPolicy, UUID> {

    List<PurchaseLimitPolicy> findByTicketTypeId(UUID ticketTypeId);

}