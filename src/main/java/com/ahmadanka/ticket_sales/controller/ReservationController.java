package com.ahmadanka.ticket_sales.controller;

import com.ahmadanka.ticket_sales.dto.ReservationResponse;
import com.ahmadanka.ticket_sales.dto.ReserveRequest;
import com.ahmadanka.ticket_sales.model.Order;
import com.ahmadanka.ticket_sales.service.ReservationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class ReservationController {

    private final ReservationService service;

    public ReservationController(ReservationService service) {
        this.service = service;
    }

    @PostMapping("/events/{eventId}/seats/{seatId}/reserve")
    public ResponseEntity<ReservationResponse> reserve(
            @PathVariable Long eventId,
            @PathVariable Long seatId,
            @Valid @RequestBody ReserveRequest req) {

        Order order = service.reserve(eventId, seatId, req.customer().trim());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ReservationResponse(order.getId(), seatId, order.getCustomer()));
    }
}