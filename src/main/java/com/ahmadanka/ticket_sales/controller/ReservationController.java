package com.ahmadanka.ticket_sales.controller;

import com.ahmadanka.ticket_sales.dto.ReservationResponse;
import com.ahmadanka.ticket_sales.model.AppUser;
import com.ahmadanka.ticket_sales.model.Order;
import com.ahmadanka.ticket_sales.repository.UserRepository;
import com.ahmadanka.ticket_sales.service.ReservationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.security.Principal;

@RestController
public class ReservationController {

    private final ReservationService service;
    private final UserRepository users;

    public ReservationController(ReservationService service, UserRepository users) {
        this.service = service;
        this.users=users;
    }

    @PostMapping("/events/{eventId}/seats/{seatId}/reserve")
    public ResponseEntity<ReservationResponse> reserve(
            @PathVariable Long eventId,
            @PathVariable Long seatId,
            Principal principal) {

        AppUser user = users.findByUsername(principal.getName()).orElseThrow();

        Order order = service.reserve(eventId, seatId, user);
        return ResponseEntity.status(HttpStatus.CREATED).body(new ReservationResponse(order.getId(), seatId, user.getUsername()));
    }
}