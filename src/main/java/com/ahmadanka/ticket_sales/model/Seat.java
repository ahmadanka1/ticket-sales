package com.ahmadanka.ticket_sales.model;

import jakarta.persistence.*;

@Entity
@Table(name = "seats",
        uniqueConstraints = @UniqueConstraint(columnNames = {"event_id", "label"}),
        indexes = @Index(name = "idx_seats_free_covering",
                columnList = "event_id, status, label, id"))
public class Seat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "event_id")
    private Event event;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false)
    private String status = "FREE";

    protected Seat() {}

    public Seat(Event event, String label){
        this.event=event;
        this.label=label;
    }

    public long getId() {
        return id;
    }

    public Event getEvent() {
        return event;
    }

    public String getLabel() {
        return label;
    }

    public String getStatus() {
        return status;
    }
}