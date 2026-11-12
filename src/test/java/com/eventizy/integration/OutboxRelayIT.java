package com.eventizy.integration;

import com.eventizy.model.*;
import com.eventizy.outbox.OutboxEvent;
import com.eventizy.outbox.OutboxRelayScheduler;
import com.eventizy.outbox.OutboxRepository;
import com.eventizy.outbox.OutboxStatus;
import com.eventizy.repository.*;
import com.eventizy.service.BookingService;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Phase 2 integration test: Transactional Outbox → Kafka relay.
 *
 * Uses @EmbeddedKafka (in-process broker) so no external Kafka is needed.
 * Proves:
 *   1. A successful booking writes a PENDING outbox event in the same transaction
 *   2. OutboxRelayScheduler publishes the event to Kafka and marks it SENT
 *   3. Relay is idempotent — running it again does not re-publish SENT events
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@EmbeddedKafka(
        partitions = 1,
        topics = {"booking.confirmed", "booking.failed"},
        brokerProperties = {"listeners=PLAINTEXT://localhost:9099", "port=9099"}
)
class OutboxRelayIT {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:17")
                    .withDatabaseName("eventizy_outbox_test")
                    .withUsername("eventizy")
                    .withPassword("eventizy");

    @DynamicPropertySource
    static void overrideProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.kafka.bootstrap-servers", () -> "localhost:9099");
        registry.add("spring.kafka.consumer.auto-offset-reset", () -> "earliest");
    }

    @Autowired BookingService bookingService;
    @Autowired OutboxRelayScheduler outboxRelayScheduler;
    @Autowired OutboxRepository outboxRepository;
    @Autowired UserRepository userRepository;
    @Autowired EventRepository eventRepository;
    @Autowired TicketTypeRepository ticketTypeRepository;
    @Autowired BookingRepository bookingRepository;
    @Autowired EmbeddedKafkaBroker embeddedKafkaBroker;

    private User user;
    private TicketType ticketType;

    @BeforeEach
    void setUp() {
        user = userRepository.save(User.builder()
                .email("outbox@test.com")
                .passwordHash("hash")
                .fullName("Outbox Test User")
                .role(Role.CUSTOMER)
                .build());

        Event event = eventRepository.save(Event.builder()
                .name("Outbox Test Event")
                .venue("Test Venue")
                .startTime(LocalDateTime.now().plusDays(7))
                .build());

        ticketType = ticketTypeRepository.save(TicketType.builder()
                .event(event)
                .name("GA")
                .totalCapacity(10)
                .remaining(10)
                .build());
    }

    @AfterEach
    void tearDown() {
        outboxRepository.deleteAll();
        bookingRepository.deleteAll();
        ticketTypeRepository.deleteAll();
        eventRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Booking creates PENDING outbox event in the same transaction")
    void booking_createsPendingOutboxEvent() {
        bookingService.bookTickets(user.getId(), ticketType.getId(), 2);

        List<OutboxEvent> events = outboxRepository.findAll();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getEventType()).isEqualTo("booking.confirmed");
        assertThat(events.get(0).getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(events.get(0).getPayload()).contains("bookingId");
    }

    @Test
    @DisplayName("OutboxRelayScheduler publishes PENDING event to Kafka and marks it SENT")
    void relay_publishesToKafkaAndMarksSent() {
        // Step 1: Create a booking (writes PENDING outbox event)
        bookingService.bookTickets(user.getId(), ticketType.getId(), 1);

        // Step 2: Manually trigger the relay (instead of waiting 5 seconds)
        outboxRelayScheduler.relay();

        // Step 3: Assert outbox row is now SENT
        List<OutboxEvent> events = outboxRepository.findAll();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(events.get(0).getSentAt()).isNotNull();

        // Step 4: Assert message arrived on Kafka topic
        Map<String, Object> consumerProps =
                KafkaTestUtils.consumerProps("outbox-it-group", "true", embeddedKafkaBroker);
        Consumer<String, String> consumer =
                new DefaultKafkaConsumerFactory<String, String>(consumerProps).createConsumer();
        embeddedKafkaBroker.consumeFromAnEmbeddedTopic(consumer, "booking.confirmed");

        ConsumerRecords<String, String> records =
                KafkaTestUtils.getRecords(consumer, Duration.ofSeconds(5));
        consumer.close();

        assertThat(records.count()).isEqualTo(1);
        assertThat(records.iterator().next().value()).contains("bookingId");
    }

    @Test
    @DisplayName("Relay is idempotent — re-running does not re-publish already SENT events")
    void relay_isIdempotent() {
        bookingService.bookTickets(user.getId(), ticketType.getId(), 1);

        outboxRelayScheduler.relay(); // first relay → SENT
        outboxRelayScheduler.relay(); // second relay → should be a no-op

        // Still only 1 SENT, not 2 messages
        assertThat(outboxRepository.findByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING)).isEmpty();
        assertThat(outboxRepository.findByStatusOrderByCreatedAtAsc(OutboxStatus.SENT)).hasSize(1);
    }
}
