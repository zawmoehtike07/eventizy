
package com.eventizy.messaging.producer;

import com.eventizy.messaging.event.BookingConfirmedEvent;
import com.eventizy.model.Booking;
import com.eventizy.outbox.OutboxEvent;
import com.eventizy.outbox.OutboxRepository;
import com.eventizy.outbox.OutboxStatus;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Writes domain events to the outbox table within the calling transaction.
 *
 * This component does NOT talk to Kafka directly.
 * It only writes a row to the outbox_events DB table, which is part of the same
 * ACID transaction as the Booking row. The OutboxRelayScheduler relays PENDING
 * rows to Kafka asynchronously.
 *
 * This eliminates the dual-write problem: if Kafka is down, the outbox row is
 * still committed, and the relay will retry until Kafka recovers.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookingEventProducer {

    private final OutboxRepository outboxRepository;
    private final JsonMapper jsonMapper;

    public void publishConfirmed(Booking booking) {

        BookingConfirmedEvent event = new BookingConfirmedEvent(
                booking.getId(),
                booking.getUser().getId(),
                booking.getTicketType().getId(),
                booking.getQuantity()
        );

        writeToOutbox(
                booking.getId().toString(),
                "booking.confirmed",
                event
        );

        log.debug("Outbox event written for booking {}", booking.getId());
    }

    private void writeToOutbox(
            String aggregateId,
            String eventType,
            Object payload
    ) {
        try {
            String json = jsonMapper.writeValueAsString(payload);

            OutboxEvent outboxEvent = OutboxEvent.builder()
                    .aggregateId(aggregateId)
                    .eventType(eventType)
                    .payload(json)
                    .status(OutboxStatus.PENDING)
                    .build();

            outboxRepository.save(outboxEvent);

        } catch (JacksonException e) {
            throw new RuntimeException(
                    "Failed to serialize outbox event payload for " + eventType,
                    e
            );
        }
    }
}
