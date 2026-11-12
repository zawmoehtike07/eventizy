package com.eventizy.unit;

import com.eventizy.exception.InsufficientCapacityException;
import com.eventizy.exception.PurchaseLimitExceededException;
import com.eventizy.messaging.producer.BookingEventProducer;
import com.eventizy.model.*;
import com.eventizy.repository.BookingRepository;
import com.eventizy.repository.PurchaseLimitPolicyRepository;
import com.eventizy.repository.TicketTypeRepository;
import com.eventizy.repository.UserRepository;
import com.eventizy.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit tests for BookingService business logic.
 * All collaborators are mocked — no Spring context, no DB, blazing fast.
 */
@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Mock TicketTypeRepository ticketTypeRepository;
    @Mock BookingRepository bookingRepository;
    @Mock UserRepository userRepository;
    @Mock PurchaseLimitPolicyRepository purchaseLimitPolicyRepository;
    @Mock BookingEventProducer bookingEventProducer;

    @InjectMocks
    BookingService bookingService;

    private UUID userId;
    private UUID ticketTypeId;
    private TicketType ticketType;
    private User user;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        ticketTypeId = UUID.randomUUID();

        Event event = Event.builder()
                .id(UUID.randomUUID())
                .name("Summer Fest")
                .venue("Arena")
                .startTime(LocalDateTime.now().plusDays(30))
                .build();

        ticketType = TicketType.builder()
                .id(ticketTypeId)
                .event(event)
                .name("General Admission")
                .totalCapacity(100)
                .remaining(10)
                .build();

        user = User.builder()
                .id(userId)
                .email("alice@example.com")
                .passwordHash("hash")
                .fullName("Alice")
                .role(Role.CUSTOMER)
                .build();
    }

    @Test
    @DisplayName("Happy path: booking confirmed, remaining decremented, outbox event written")
    void happyPath_bookingConfirmed() {
        // Given
        when(ticketTypeRepository.findByIdForUpdate(ticketTypeId))
                .thenReturn(Optional.of(ticketType));
        when(purchaseLimitPolicyRepository.findActivePolicy(eq(ticketTypeId), any()))
                .thenReturn(Optional.empty()); // no policy — no limit
        when(userRepository.getReferenceById(userId)).thenReturn(user);
        when(bookingRepository.save(any())).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(UUID.randomUUID());
            return b;
        });

        // When
        var response = bookingService.bookTickets(userId, ticketTypeId, 3);

        // Then
        assertThat(response.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(response.quantity()).isEqualTo(3);
        assertThat(ticketType.getRemaining()).isEqualTo(7); // 10 - 3
        verify(bookingRepository).save(any(Booking.class));
        verify(bookingEventProducer).publishConfirmed(any(Booking.class));
    }

    @Test
    @DisplayName("Insufficient capacity: throws InsufficientCapacityException")
    void insufficientCapacity_throws() {
        // Given: only 2 remaining, user wants 3
        ticketType.setRemaining(2);
        when(ticketTypeRepository.findByIdForUpdate(ticketTypeId))
                .thenReturn(Optional.of(ticketType));
        when(purchaseLimitPolicyRepository.findActivePolicy(eq(ticketTypeId), any()))
                .thenReturn(Optional.empty());

        // When / Then
        assertThatThrownBy(() -> bookingService.bookTickets(userId, ticketTypeId, 3))
                .isInstanceOf(InsufficientCapacityException.class)
                .hasMessageContaining("Insufficient capacity");

        verify(bookingRepository, never()).save(any());
        verify(bookingEventProducer, never()).publishConfirmed(any());
    }

    @Test
    @DisplayName("Purchase limit exceeded: throws PurchaseLimitExceededException")
    void purchaseLimitExceeded_throws() {
        // Given: active policy max=5, user already has 4, requesting 2
        PurchaseLimitPolicy policy = PurchaseLimitPolicy.builder()
                .id(UUID.randomUUID())
                .ticketType(ticketType)
                .maxPerUser(5)
                .effectiveFrom(LocalDateTime.now().minusDays(1))
                .effectiveTo(LocalDateTime.now().plusDays(1))
                .build();

        when(ticketTypeRepository.findByIdForUpdate(ticketTypeId))
                .thenReturn(Optional.of(ticketType)); // remaining=10
        when(purchaseLimitPolicyRepository.findActivePolicy(eq(ticketTypeId), any()))
                .thenReturn(Optional.of(policy));
        when(bookingRepository.sumConfirmedQuantity(userId, ticketTypeId))
                .thenReturn(4); // already bought 4

        // When / Then
        assertThatThrownBy(() -> bookingService.bookTickets(userId, ticketTypeId, 2))
                .isInstanceOf(PurchaseLimitExceededException.class)
                .hasMessageContaining("Purchase limit exceeded");

        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Boundary: exactly at capacity limit — should succeed")
    void exactCapacity_succeeds() {
        // Given: remaining=5, requesting 5
        ticketType.setRemaining(5);
        when(ticketTypeRepository.findByIdForUpdate(ticketTypeId))
                .thenReturn(Optional.of(ticketType));
        when(purchaseLimitPolicyRepository.findActivePolicy(eq(ticketTypeId), any()))
                .thenReturn(Optional.empty());
        when(userRepository.getReferenceById(userId)).thenReturn(user);
        when(bookingRepository.save(any())).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(UUID.randomUUID());
            return b;
        });

        var response = bookingService.bookTickets(userId, ticketTypeId, 5);

        assertThat(response.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(ticketType.getRemaining()).isEqualTo(0);
    }

    @Test
    @DisplayName("Boundary: exactly at purchase limit — should succeed")
    void exactPurchaseLimit_succeeds() {
        // Given: policy maxPerUser=3, user has 0, requesting 3
        PurchaseLimitPolicy policy = PurchaseLimitPolicy.builder()
                .id(UUID.randomUUID())
                .ticketType(ticketType)
                .maxPerUser(3)
                .effectiveFrom(LocalDateTime.now().minusDays(1))
                .effectiveTo(LocalDateTime.now().plusDays(1))
                .build();

        when(ticketTypeRepository.findByIdForUpdate(ticketTypeId))
                .thenReturn(Optional.of(ticketType));
        when(purchaseLimitPolicyRepository.findActivePolicy(eq(ticketTypeId), any()))
                .thenReturn(Optional.of(policy));
        when(bookingRepository.sumConfirmedQuantity(userId, ticketTypeId)).thenReturn(0);
        when(userRepository.getReferenceById(userId)).thenReturn(user);
        when(bookingRepository.save(any())).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(UUID.randomUUID());
            return b;
        });

        var response = bookingService.bookTickets(userId, ticketTypeId, 3);
        assertThat(response.status()).isEqualTo(BookingStatus.CONFIRMED);
    }

    @Test
    @DisplayName("No active policy: no per-user limit enforced")
    void noActivePolicy_noLimitEnforced() {
        // Given: remaining=10, no active policy, user wants 10
        when(ticketTypeRepository.findByIdForUpdate(ticketTypeId))
                .thenReturn(Optional.of(ticketType));
        when(purchaseLimitPolicyRepository.findActivePolicy(eq(ticketTypeId), any()))
                .thenReturn(Optional.empty()); // no policy
        when(userRepository.getReferenceById(userId)).thenReturn(user);
        when(bookingRepository.save(any())).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setId(UUID.randomUUID());
            return b;
        });

        var response = bookingService.bookTickets(userId, ticketTypeId, 10);
        assertThat(response.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(ticketType.getRemaining()).isEqualTo(0);
    }
}
