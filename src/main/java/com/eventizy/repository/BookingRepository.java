package com.eventizy.repository;

import com.eventizy.model.Booking;
import com.eventizy.model.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {
    List<Booking> findByUserIdAndTicketTypeIdAndStatus(UUID userId, UUID ticketTypeId, BookingStatus status);
}