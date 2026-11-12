package com.eventizy.service;

import com.eventizy.dto.response.BookingResponse;
import com.eventizy.exception.InsufficientCapacityException;
import com.eventizy.exception.PurchaseLimitExceededException;
import com.eventizy.messaging.producer.BookingEventProducer;
import com.eventizy.model.Booking;
import com.eventizy.model.BookingStatus;
import com.eventizy.model.PurchaseLimitPolicy;
import com.eventizy.model.TicketType;
import com.eventizy.model.User;
import com.eventizy.repository.BookingRepository;
import com.eventizy.repository.PurchaseLimitPolicyRepository;
import com.eventizy.repository.TicketTypeRepository;
import com.eventizy.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Core booking service — the "money shot" of this project.
 *
 * Every bookTickets() call runs inside a single @Transactional with:
 *   1. Pessimistic WRITE lock on TicketType (SELECT FOR UPDATE) — serialises concurrent callers
 *   2. Active purchase-limit policy check
 *   3. Per-user confirmed-quantity sum check
 *   4. Remaining capacity check
 *   5. Atomic decrement + Booking insert
 *   6. Outbox event written in the same transaction (Phase 2)
 *
 * If ANY step fails, the entire transaction rolls back — guaranteeing all-or-nothing semantics.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookingService {

    private final TicketTypeRepository ticketTypeRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final PurchaseLimitPolicyRepository purchaseLimitPolicyRepository;
    private final BookingEventProducer bookingEventProducer;

    /**
     * @param userId      the authenticated user's UUID (extracted from JWT — no extra DB call)
     * @param ticketTypeId the ticket type to book
     * @param qty          number of tickets requested (must be ≥ 1)
     * @return BookingResponse for the newly confirmed booking
     * @throws PurchaseLimitExceededException if user would exceed their dynamic per-user limit
     * @throws InsufficientCapacityException  if fewer tickets remain than requested
     */
    @Transactional
    public BookingResponse bookTickets(UUID userId, UUID ticketTypeId, int qty) {

        // ── Step 1: Pessimistic write lock ───────────────────────────────────
        // All concurrent threads serialise here. The first thread to acquire the
        // lock proceeds; the rest wait until it commits or rolls back.
        TicketType ticketType = ticketTypeRepository.findByIdForUpdate(ticketTypeId)
                .orElseThrow(() -> new IllegalArgumentException("TicketType not found: " + ticketTypeId));

        // ── Step 2: Resolve active purchase-limit policy ─────────────────────
        LocalDateTime now = LocalDateTime.now();
        Optional<PurchaseLimitPolicy> policyOpt =
                purchaseLimitPolicyRepository.findActivePolicy(ticketTypeId, now);

        // ── Step 3: Enforce per-user limit ────────────────────────────────────
        if (policyOpt.isPresent()) {
            int maxPerUser = policyOpt.get().getMaxPerUser();
            int alreadyBooked = bookingRepository.sumConfirmedQuantity(userId, ticketTypeId);
            if (alreadyBooked + qty > maxPerUser) {
                throw new PurchaseLimitExceededException(
                        "Purchase limit exceeded: max " + maxPerUser + " per user, you have already booked "
                                + alreadyBooked);
            }
        }

        // ── Step 4: Capacity check ────────────────────────────────────────────
        if (ticketType.getRemaining() < qty) {
            throw new InsufficientCapacityException(
                    "Insufficient capacity: " + ticketType.getRemaining() + " remaining, requested " + qty);
        }

        // ── Step 5: Decrement remaining + persist Booking (all-or-nothing) ───
        ticketType.setRemaining(ticketType.getRemaining() - qty);
        ticketTypeRepository.save(ticketType);

        User user = userRepository.getReferenceById(userId); // lazy proxy, avoids SELECT

        Booking booking = Booking.builder()
                .user(user)
                .ticketType(ticketType)
                .quantity(qty)
                .status(BookingStatus.CONFIRMED)
                .build();
        bookingRepository.save(booking);

        // ── Step 6: Write outbox event (Phase 2) ─────────────────────────────
        // Written in the SAME transaction: if the booking commits, the outbox
        // row commits. The OutboxRelayScheduler will pick it up and publish to Kafka.
        bookingEventProducer.publishConfirmed(booking);

        return BookingResponse.from(booking);
    }
}
