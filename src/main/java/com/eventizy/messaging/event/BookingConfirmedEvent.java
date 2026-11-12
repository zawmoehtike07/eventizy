package com.eventizy.messaging.event;

import java.util.UUID;

/**
 * Domain event published to the "booking.confirmed" Kafka topic via the transactional outbox.
 * Written as a JSON payload in the OutboxEvent table within the booking transaction.
 */
public record BookingConfirmedEvent(
        UUID bookingId,
        UUID userId,
        UUID ticketTypeId,
        int quantity
) {}
