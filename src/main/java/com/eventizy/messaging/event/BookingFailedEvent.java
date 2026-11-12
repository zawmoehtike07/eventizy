package com.eventizy.messaging.event;

import java.util.UUID;

/**
 * Domain event published to the "booking.failed" Kafka topic.
 */
public record BookingFailedEvent(
        UUID ticketTypeId,
        UUID userId,
        String reason
) {}
