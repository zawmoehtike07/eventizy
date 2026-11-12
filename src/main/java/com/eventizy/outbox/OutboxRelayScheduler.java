package com.eventizy.outbox;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Outbox relay scheduler — polls PENDING outbox rows every 5 seconds and publishes
 * them to Kafka. Marks each row as SENT after successful publication.
 *
 * If Kafka is unavailable, the send throws an exception which is caught; the row
 * remains PENDING and is retried on the next poll cycle. This gives at-least-once
 * delivery semantics (consumers must be idempotent).
 *
 * @ConditionalOnBean(KafkaTemplate.class) ensures this component is only created
 * when Kafka auto-configuration is active, so Phase 1 tests can exclude Kafka
 * without any bean wiring issues.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnBean(KafkaTemplate.class)
public class OutboxRelayScheduler {

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public void relay() {
        List<OutboxEvent> pending = outboxRepository.findByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING);

        if (pending.isEmpty()) {
            return;
        }

        log.debug("Relaying {} pending outbox event(s) to Kafka", pending.size());

        for (OutboxEvent event : pending) {
            try {
                kafkaTemplate.send(event.getEventType(), event.getAggregateId(), event.getPayload()).get();
                event.setStatus(OutboxStatus.SENT);
                event.setSentAt(LocalDateTime.now());
                outboxRepository.save(event);
                log.info("Outbox event {} relayed to topic '{}'", event.getId(), event.getEventType());
            } catch (Exception e) {
                // Leave as PENDING — will be retried on next poll
                log.warn("Failed to relay outbox event {} to '{}': {}",
                        event.getId(), event.getEventType(), e.getMessage());
            }
        }
    }
}
