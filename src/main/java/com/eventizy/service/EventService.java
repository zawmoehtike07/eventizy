package com.eventizy.service;

import com.eventizy.dto.request.EventRequest;
import com.eventizy.model.Event;
import com.eventizy.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EventService {

    private final EventRepository eventRepository;

    public List<Event> getAllEvents() {
        return eventRepository.findAll();
    }

    public Event getEventById(UUID id) {
        return eventRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Event not found: " + id));
    }

    @Transactional
    public Event createEvent(EventRequest request) {
        Event event = Event.builder()
                .name(request.name())
                .description(request.description())
                .venue(request.venue())
                .startTime(request.startTime())
                .build();
        return eventRepository.save(event);
    }
}
