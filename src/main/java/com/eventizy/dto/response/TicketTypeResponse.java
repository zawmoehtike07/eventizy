package com.eventizy.dto.response;

import com.eventizy.model.TicketType;

import java.util.UUID;

public record TicketTypeResponse(
        UUID id,
        UUID eventId,
        String name,
        int totalCapacity,
        int remaining
) {
    public static TicketTypeResponse from(TicketType tt) {
        return new TicketTypeResponse(
                tt.getId(),
                tt.getEvent().getId(),
                tt.getName(),
                tt.getTotalCapacity(),
                tt.getRemaining()
        );
    }
}
