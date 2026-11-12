package com.eventizy.controller;

import com.eventizy.dto.request.TicketTypeRequest;
import com.eventizy.dto.response.TicketTypeResponse;
import com.eventizy.service.TicketTypeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class TicketTypeController {

    private final TicketTypeService ticketTypeService;

    /** Public: list ticket types for an event (shows remaining count for the frontend). */
    @GetMapping("/events/{eventId}/ticket-types")
    public List<TicketTypeResponse> getByEvent(@PathVariable UUID eventId) {
        return ticketTypeService.getByEventId(eventId).stream()
                .map(TicketTypeResponse::from)
                .toList();
    }

    /** Public: get a single ticket type by ID. */
    @GetMapping("/ticket-types/{id}")
    public TicketTypeResponse getById(@PathVariable UUID id) {
        return TicketTypeResponse.from(ticketTypeService.getById(id));
    }

    /** Admin only: create a ticket type for an event. */
    @PostMapping("/events/{eventId}/ticket-types")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public TicketTypeResponse create(
            @PathVariable UUID eventId,
            @Valid @RequestBody TicketTypeRequest request
    ) {
        return TicketTypeResponse.from(ticketTypeService.create(eventId, request));
    }
}
