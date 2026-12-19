package com.ahmadanka.ticket_sales.service;

import com.ahmadanka.ticket_sales.model.Order;

public record ReserveResult(Order order, boolean created) {}
