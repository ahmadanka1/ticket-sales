package com.ahmadanka.ticket_sales.repository;

import com.ahmadanka.ticket_sales.model.Event;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventRepository extends JpaRepository<Event, Long> {
}