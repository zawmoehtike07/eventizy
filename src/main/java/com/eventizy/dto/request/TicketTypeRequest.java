package com.eventizy.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record TicketTypeRequest(
        @NotBlank String name,
        @Min(1) int totalCapacity
) {}
