package com.eventizy.messaging.consumer;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Notification consumer — simulates email/SMS notifications triggered by booking events.
 *
 * In Phase 2 this just logs; in a real system it would call an email/SMS API or
 * write to a notifications table for a separate notification service to pick up.
 *
 * @ConditionalOnBean(KafkaTemplate.class) ensures this is only active when Kafka
 * auto-configuration is present.
 */
@Slf4j
@Component
@ConditionalOnBean(KafkaTemplate.class)
public class NotificationConsumer {

    @KafkaListener(topics = "booking.confirmed", groupId = "eventizy-notification-group")
    public void handleBookingConfirmed(String payload) {
        log.info("[NOTIFICATION] Booking confirmed — sending confirmation email. Payload: {}", payload);
        // TODO (Phase 3+): call email/SMS provider or write to notifications table
    }

    @KafkaListener(topics = "booking.failed", groupId = "eventizy-notification-group")
    public void handleBookingFailed(String payload) {
        log.info("[NOTIFICATION] Booking failed — notifying user. Payload: {}", payload);
    }
}
