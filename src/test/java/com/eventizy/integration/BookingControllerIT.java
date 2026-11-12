package com.eventizy.integration;

import com.eventizy.dto.request.BookingRequest;
import com.eventizy.dto.request.LoginRequest;
import com.eventizy.dto.request.RegisterRequest;
import com.eventizy.dto.response.AuthResponse;
import com.eventizy.dto.response.BookingResponse;
import com.eventizy.model.BookingStatus;
import com.eventizy.model.Event;
import com.eventizy.model.TicketType;
import com.eventizy.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Full HTTP integration test for the booking and auth controllers.
 * Exercises the entire stack: HTTP → Controller → Service → DB.
 */
class BookingControllerIT extends AbstractIntegrationTest {

    @Autowired TestRestTemplate restTemplate;
    @Autowired EventRepository eventRepository;
    @Autowired TicketTypeRepository ticketTypeRepository;
    @Autowired BookingRepository bookingRepository;
    @Autowired UserRepository userRepository;
    @Autowired OutboxRepository outboxRepository;

    private Event event;
    private TicketType ticketType;

    @BeforeEach
    void setUp() {
        event = eventRepository.save(Event.builder()
                .name("Controller IT Event")
                .venue("Test Venue")
                .startTime(LocalDateTime.now().plusDays(30))
                .build());

        ticketType = ticketTypeRepository.save(TicketType.builder()
                .event(event)
                .name("Standard")
                .totalCapacity(50)
                .remaining(50)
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
    @DisplayName("POST /auth/register → 201 with JWT")
    void register_returns201WithToken() {
        var request = new RegisterRequest("new@example.com", "password123", "New User");
        ResponseEntity<AuthResponse> response = restTemplate.postForEntity("/auth/register", request, AuthResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().token()).isNotBlank();
        assertThat(response.getBody().email()).isEqualTo("new@example.com");
    }

    @Test
    @DisplayName("POST /auth/login with valid credentials → 200 with JWT")
    void login_withValidCredentials_returnsToken() {
        // Register first
        restTemplate.postForEntity("/auth/register",
                new RegisterRequest("login@example.com", "password123", "Login User"),
                AuthResponse.class);

        // Then login
        ResponseEntity<AuthResponse> response = restTemplate.postForEntity("/auth/login",
                new LoginRequest("login@example.com", "password123"), AuthResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().token()).isNotBlank();
    }

    @Test
    @DisplayName("POST /bookings with valid JWT → 201 with CONFIRMED booking")
    void book_withValidJwt_returns201() {
        // Register and get token
        ResponseEntity<AuthResponse> authResponse = restTemplate.postForEntity("/auth/register",
                new RegisterRequest("booker@example.com", "password123", "Booker"),
                AuthResponse.class);
        String token = authResponse.getBody().token();

        // Book tickets
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        var bookingRequest = new BookingRequest(ticketType.getId(), 2);

        ResponseEntity<BookingResponse> response = restTemplate.exchange(
                "/bookings", HttpMethod.POST,
                new HttpEntity<>(bookingRequest, headers),
                BookingResponse.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(response.getBody().quantity()).isEqualTo(2);
    }

    @Test
    @DisplayName("POST /bookings without JWT → 401 Unauthorized")
    void book_withoutJwt_returns401() {
        var bookingRequest = new BookingRequest(ticketType.getId(), 1);
        ResponseEntity<String> response = restTemplate.postForEntity("/bookings", bookingRequest, String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("POST /bookings with insufficient capacity → 409 Conflict")
    void book_withInsufficientCapacity_returns409() {
        // Set remaining to 1 (want 5)
        ticketType.setRemaining(1);
        ticketTypeRepository.save(ticketType);

        ResponseEntity<AuthResponse> authResponse = restTemplate.postForEntity("/auth/register",
                new RegisterRequest("capacity@example.com", "password123", "Capacity User"),
                AuthResponse.class);
        String token = authResponse.getBody().token();

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        var bookingRequest = new BookingRequest(ticketType.getId(), 5);

        ResponseEntity<String> response = restTemplate.exchange(
                "/bookings", HttpMethod.POST,
                new HttpEntity<>(bookingRequest, headers),
                String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("GET /events → 200 with event list (public endpoint)")
    void getAllEvents_isPublic() {
        ResponseEntity<String> response = restTemplate.getForEntity("/events", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("Duplicate email registration → 400 Bad Request")
    void duplicateEmail_returns400() {
        var request = new RegisterRequest("dup@example.com", "password123", "User");
        restTemplate.postForEntity("/auth/register", request, AuthResponse.class);

        // Second registration with same email
        ResponseEntity<String> response = restTemplate.postForEntity("/auth/register", request, String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
