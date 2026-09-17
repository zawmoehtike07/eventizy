package com.eventizy.repository;

import java.util.UUID;
import com.eventizy.model.Event;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, UUID> {
}
