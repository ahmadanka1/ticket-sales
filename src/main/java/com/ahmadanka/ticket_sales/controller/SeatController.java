package com.ahmadanka.ticket_sales.controller;


import com.ahmadanka.ticket_sales.dto.SeatResponse;
import com.ahmadanka.ticket_sales.repository.EventRepository;
import com.ahmadanka.ticket_sales.repository.SeatRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class SeatController {

    private final SeatRepository seats;
    private final EventRepository events;

    public SeatController(SeatRepository seats, EventRepository events) {
        this.seats = seats;
        this.events = events;
    }

    @GetMapping("/events/{eventId}/seats/free")
    public ResponseEntity<List<SeatResponse>> listFree(@PathVariable Long eventId) {
        if(!events.existsById(eventId)){
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(seats.findFreeByEventId(eventId));
    }
}