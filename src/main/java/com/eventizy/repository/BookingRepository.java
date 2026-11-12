package com.eventizy.repository;

import com.eventizy.model.Booking;
import com.eventizy.model.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    List<Booking> findByUserIdAndTicketTypeIdAndStatus(UUID userId, UUID ticketTypeId, BookingStatus status);

    /**
     * Sums the total confirmed ticket quantity already purchased by a user for a given ticket type.
     * Used in BookingService to enforce per-user purchase limits.
     * Returns 0 (via COALESCE) when the user has no prior confirmed bookings.
     */
    @Query("""
            SELECT COALESCE(SUM(b.quantity), 0)
            FROM Booking b
            WHERE b.user.id = :userId
              AND b.ticketType.id = :ticketTypeId
              AND b.status = 'CONFIRMED'
            """)
    int sumConfirmedQuantity(
            @Param("userId") UUID userId,
            @Param("ticketTypeId") UUID ticketTypeId
    );
}