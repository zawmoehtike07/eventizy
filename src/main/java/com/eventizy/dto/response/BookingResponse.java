package com.eventizy.dto.response;

import com.eventizy.model.Booking;
import com.eventizy.model.BookingStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record BookingResponse(
        UUID bookingId,
        BookingStatus status,
        int quantity,
        UUID ticketTypeId,
        LocalDateTime createdAt
) {
    public static BookingResponse from(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                booking.getStatus(),
                booking.getQuantity(),
                booking.getTicketType().getId(),
                booking.getCreatedAt()
        );
    }
}
