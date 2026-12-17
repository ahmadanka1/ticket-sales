package com.ahmadanka.ticket_sales.service;

import com.ahmadanka.ticket_sales.error.SeatNotFoundException;
import com.ahmadanka.ticket_sales.error.SeatTakenException;
import com.ahmadanka.ticket_sales.model.Order;
import com.ahmadanka.ticket_sales.model.Seat;
import com.ahmadanka.ticket_sales.repository.OrderRepository;
import com.ahmadanka.ticket_sales.repository.SeatRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationService {
    private final SeatRepository seats;
    private final OrderRepository orders;

    public ReservationService(SeatRepository seats, OrderRepository orders) {
        this.seats = seats;
        this.orders = orders;
    }

    @Transactional
    public Order reserve(Long eventId, Long seatId, String customer) {
        int updated = seats.reserveIfFree(seatId, eventId);
        if (updated == 0) {
            if (!seats.existsByIdAndEventId(seatId, eventId)) {
                throw new SeatNotFoundException();
            }
            throw new SeatTakenException();
        }

        Seat seat = seats.getReferenceById(seatId);
        return orders.save(new Order(seat, customer));
    }
}