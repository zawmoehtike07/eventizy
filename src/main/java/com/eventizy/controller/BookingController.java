package com.eventizy.controller;

import com.eventizy.dto.request.BookingRequest;
import com.eventizy.dto.response.BookingResponse;
import com.eventizy.security.UserPrincipal;
import com.eventizy.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;

    /**
     * Book tickets for the authenticated user.
     * The userId is extracted from the JWT via @AuthenticationPrincipal — no extra DB lookup.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BookingResponse book(
            @Valid @RequestBody BookingRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return bookingService.bookTickets(principal.userId(), request.ticketTypeId(), request.quantity());
    }
}
