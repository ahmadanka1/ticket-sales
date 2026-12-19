package com.ahmadanka.ticket_sales.dto;

import java.time.Instant;

public record OrderResponse(Long orderId, Long seatId, Long eventId, String seatLabel, Instant createdAt) {

}
