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

//    @Column(nullable = false)
//    private String customer;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private AppUser owner;
    private Instant createdAt = Instant.now();

    protected Order() {}

    public Order(Seat seat, AppUser owner) {
        this.seat = seat;
        this.owner=owner;
    }

    public Long getId() {
        return id;
    }

    public Seat getSeat() {
        return seat;
    }

    public AppUser getOwner() {
        return owner;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}