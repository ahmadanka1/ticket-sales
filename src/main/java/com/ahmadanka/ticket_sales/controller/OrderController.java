package com.ahmadanka.ticket_sales.controller;

import com.ahmadanka.ticket_sales.dto.OrderResponse;
import com.ahmadanka.ticket_sales.error.OrderNotFoundException;
import com.ahmadanka.ticket_sales.model.AppUser;
import com.ahmadanka.ticket_sales.repository.OrderRepository;
import com.ahmadanka.ticket_sales.repository.UserRepository;
import com.ahmadanka.ticket_sales.service.ReservationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
public class OrderController {

    private final OrderRepository orders;
    private final UserRepository users;
    private  final ReservationService service;

    public OrderController(OrderRepository orders, UserRepository users, ReservationService service){
        this.orders=orders;
        this.users=users;
        this.service=service;
    }

    @GetMapping("/orders")
    public List<OrderResponse> mine(Principal principal) {
        AppUser user = users.findByUsername(principal.getName()).orElseThrow();
        return orders.findAllForOwner(user.getId());
    }

    @GetMapping("/orders/{id}")
    public ResponseEntity<OrderResponse> one(@PathVariable Long id, Principal principal) {
        AppUser user = users.findByUsername(principal.getName()).orElseThrow();

        OrderResponse order = orders.findOneForOwner(id, user.getId()).orElseThrow(OrderNotFoundException::new);
        return ResponseEntity.ok(order);
    }

    @DeleteMapping("/orders/{id}")
    public ResponseEntity<Void> cancel(@PathVariable Long id, Principal principal) {
        AppUser user = users.findByUsername(principal.getName()).orElseThrow();
        service.cancel(id, user);
        return ResponseEntity.noContent().build();
    }
}
