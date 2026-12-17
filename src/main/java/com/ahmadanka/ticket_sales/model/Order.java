package com.ahmadanka.ticket_sales.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "orders")   // "order" is a reserved SQL word, so we avoid it
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false)
    @JoinColumn(name = "seat_id", unique = true)
    private Seat seat;

    @Column(nullable = false)
    private String customer;

    private Instant createdAt = Instant.now();

    protected Order() {}

    public Order(Seat seat, String customer) {
        this.seat = seat;
        this.customer = customer;
    }

    public Long getId() {
        return id;
    }

    public Seat getSeat() {
        return seat;
    }

    public String getCustomer() {
        return customer;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}