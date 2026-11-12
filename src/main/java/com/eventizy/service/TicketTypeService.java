package com.eventizy.service;

import com.eventizy.dto.request.TicketTypeRequest;
import com.eventizy.model.Event;
import com.eventizy.model.TicketType;
import com.eventizy.repository.EventRepository;
import com.eventizy.repository.TicketTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TicketTypeService {

    private final TicketTypeRepository ticketTypeRepository;
    private final EventRepository eventRepository;

    public List<TicketType> getByEventId(UUID eventId) {
        return ticketTypeRepository.findByEventId(eventId);
    }

    public TicketType getById(UUID id) {
        return ticketTypeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("TicketType not found: " + id));
    }

    @Transactional
    public TicketType create(UUID eventId, TicketTypeRequest request) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new IllegalArgumentException("Event not found: " + eventId));

        TicketType ticketType = TicketType.builder()
                .event(event)
                .name(request.name())
                .totalCapacity(request.totalCapacity())
                .remaining(request.totalCapacity()) // remaining starts equal to total
                .build();

        return ticketTypeRepository.save(ticketType);
    }
}
