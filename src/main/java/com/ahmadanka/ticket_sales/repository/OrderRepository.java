package com.ahmadanka.ticket_sales.repository;

import com.ahmadanka.ticket_sales.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, Long> {
}
