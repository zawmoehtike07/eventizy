package com.eventizy.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Kafka topic definitions for Phase 2.
 * Spring Kafka's KafkaAdmin will auto-create these topics if they don't exist.
 *
 * KafkaTemplate and ConsumerFactory are fully auto-configured by Spring Boot
 * from application.properties — no manual bean definitions needed.
 */
@Configuration
@EnableKafka
public class KafkaConfig {

    @Bean
    public NewTopic bookingConfirmedTopic() {
        return TopicBuilder.name("booking.confirmed")
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic bookingFailedTopic() {
        return TopicBuilder.name("booking.failed")
                .partitions(3)
                .replicas(1)
                .build();
    }
}
