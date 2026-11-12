package com.eventizy;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling // Required by OutboxRelayScheduler (Phase 2)
public class EventizyApplication {

    public static void main(String[] args) {
        SpringApplication.run(EventizyApplication.class, args);
    }

}
