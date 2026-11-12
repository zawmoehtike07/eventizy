package com.eventizy.integration;

import com.eventizy.exception.InsufficientCapacityException;
import com.eventizy.model.*;
import com.eventizy.repository.*;
import com.eventizy.service.BookingService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Concurrency integration test — the "money slide" of Phase 1.
 *
 * Proves that BookingService's pessimistic locking guarantees:
 *   1. Exactly the available capacity is sold (never over-sold)
 *   2. All-or-nothing semantics: a multi-ticket request either fully succeeds or fully fails
 *
 * Uses a real PostgreSQL database via Testcontainers.
 * Kafka is excluded so this test has zero external broker dependencies.
 */
class BookingConcurrencyIT extends AbstractIntegrationTest {

    @Autowired BookingService bookingService;
    @Autowired BookingRepository bookingRepository;
    @Autowired UserRepository userRepository;
    @Autowired EventRepository eventRepository;
    @Autowired TicketTypeRepository ticketTypeRepository;
    @Autowired OutboxRepository outboxRepository;

    private Event event;
    private TicketType ticketType;

    @BeforeEach
    void setUp() {
        event = eventRepository.save(Event.builder()
                .name("Concurrency Test Event")
                .venue("Test Arena")
                .startTime(LocalDateTime.now().plusDays(7))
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
    @DisplayName("100 concurrent threads, 5 available tickets → exactly 5 CONFIRMED")
    void oneHundredThreadsFiveTickets_exactlyFiveConfirmed() throws InterruptedException {
        // ── Seed ─────────────────────────────────────────────────────────────
        final int CAPACITY = 5;
        final int THREADS = 100;
        final int QTY_PER_REQUEST = 1;

        ticketType = ticketTypeRepository.save(TicketType.builder()
                .event(event)
                .name("GA")
                .totalCapacity(CAPACITY)
                .remaining(CAPACITY)
                .build());

        // Create THREADS users — each user books independently
        List<UUID> userIds = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            User u = userRepository.save(User.builder()
                    .email("user" + i + "@test.com")
                    .passwordHash("hash")
                    .fullName("User " + i)
                    .role(Role.CUSTOMER)
                    .build());
            userIds.add(u.getId());
        }

        // ── Fire 100 concurrent threads ───────────────────────────────────────
        ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        CountDownLatch startGate = new CountDownLatch(1); // all threads start simultaneously
        CountDownLatch doneLatch = new CountDownLatch(THREADS);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        for (int i = 0; i < THREADS; i++) {
            final UUID uid = userIds.get(i);
            executor.submit(() -> {
                try {
                    startGate.await(); // wait until all threads are ready
                    bookingService.bookTickets(uid, ticketType.getId(), QTY_PER_REQUEST);
                    successCount.incrementAndGet();
                } catch (InsufficientCapacityException e) {
                    failCount.incrementAndGet();
                } catch (Exception e) {
                    failCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startGate.countDown(); // release all threads at once
        doneLatch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        // ── Assert ────────────────────────────────────────────────────────────
        long confirmedInDb = bookingRepository.findAll().stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .count();

        TicketType refreshed = ticketTypeRepository.findById(ticketType.getId()).orElseThrow();

        System.out.printf("%n=== Concurrency Test 1 Results ===%n");
        System.out.printf("Threads: %d | Capacity: %d | Qty/request: %d%n", THREADS, CAPACITY, QTY_PER_REQUEST);
        System.out.printf("Successes: %d | Failures: %d%n", successCount.get(), failCount.get());
        System.out.printf("CONFIRMED bookings in DB: %d | remaining in DB: %d%n%n",
                confirmedInDb, refreshed.getRemaining());

        assertThat(successCount.get())
                .as("Exactly %d threads should succeed", CAPACITY)
                .isEqualTo(CAPACITY);
        assertThat(failCount.get())
                .as("Exactly %d threads should fail", THREADS - CAPACITY)
                .isEqualTo(THREADS - CAPACITY);
        assertThat(confirmedInDb)
                .as("Exactly %d CONFIRMED bookings in DB", CAPACITY)
                .isEqualTo(CAPACITY);
        assertThat(refreshed.getRemaining())
                .as("remaining should be 0 after all capacity is exhausted")
                .isEqualTo(0);
    }

    @Test
    @DisplayName("All-or-nothing: 10 threads each wanting all 10 tickets → exactly 1 CONFIRMED")
    void allOrNothing_tenThreadsTenTickets_exactlyOneConfirmed() throws InterruptedException {
        // ── Seed ─────────────────────────────────────────────────────────────
        final int CAPACITY = 10;
        final int THREADS = 10;
        final int QTY_PER_REQUEST = 10; // each user wants ALL tickets

        ticketType = ticketTypeRepository.save(TicketType.builder()
                .event(event)
                .name("VIP All-or-Nothing")
                .totalCapacity(CAPACITY)
                .remaining(CAPACITY)
                .build());

        List<UUID> userIds = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            User u = userRepository.save(User.builder()
                    .email("vip" + i + "@test.com")
                    .passwordHash("hash")
                    .fullName("VIP " + i)
                    .role(Role.CUSTOMER)
                    .build());
            userIds.add(u.getId());
        }

        // ── Fire concurrent threads ───────────────────────────────────────────
        ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(THREADS);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        for (int i = 0; i < THREADS; i++) {
            final UUID uid = userIds.get(i);
            executor.submit(() -> {
                try {
                    startGate.await();
                    bookingService.bookTickets(uid, ticketType.getId(), QTY_PER_REQUEST);
                    successCount.incrementAndGet();
                } catch (InsufficientCapacityException e) {
                    failCount.incrementAndGet();
                } catch (Exception e) {
                    failCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startGate.countDown();
        doneLatch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        // ── Assert ────────────────────────────────────────────────────────────
        long confirmedInDb = bookingRepository.findAll().stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .count();
        long confirmedQty = bookingRepository.findAll().stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .mapToLong(Booking::getQuantity)
                .sum();
        TicketType refreshed = ticketTypeRepository.findById(ticketType.getId()).orElseThrow();

        System.out.printf("%n=== All-or-Nothing Test Results ===%n");
        System.out.printf("Threads: %d | Capacity: %d | Qty/request: %d%n", THREADS, CAPACITY, QTY_PER_REQUEST);
        System.out.printf("Successes: %d | Failures: %d%n", successCount.get(), failCount.get());
        System.out.printf("CONFIRMED bookings in DB: %d | Total qty sold: %d | remaining: %d%n%n",
                confirmedInDb, confirmedQty, refreshed.getRemaining());

        assertThat(successCount.get())
                .as("Exactly 1 thread should win all 10 tickets")
                .isEqualTo(1);
        assertThat(failCount.get())
                .as("The other 9 threads should fail (capacity already at 0)")
                .isEqualTo(THREADS - 1);
        assertThat(confirmedQty)
                .as("Total sold quantity must equal exactly the capacity (all-or-nothing)")
                .isEqualTo(CAPACITY);
        assertThat(refreshed.getRemaining())
                .as("remaining must be 0 — no partial sells")
                .isEqualTo(0);
    }
}
