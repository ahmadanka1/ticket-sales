package com.ahmadanka.ticket_sales.repository;

import com.ahmadanka.ticket_sales.dto.OrderResponse;
import com.ahmadanka.ticket_sales.model.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {
    @Query("select new com.ahmadanka.ticket_sales.dto.OrderResponse(o.id, s.id, s.event.id, s.label, o.createdAt) " +
            "from Order o join o.seat s where o.owner.id = :ownerId order by o.id")
    List<OrderResponse> findAllForOwner(@Param("ownerId") Long ownerId);

    @Query("select new com.ahmadanka.ticket_sales.dto.OrderResponse(o.id, s.id, s.event.id, s.label, o.createdAt) " +
            "from Order o join o.seat s where o.id = :id and o.owner.id = :ownerId")
    Optional<OrderResponse> findOneForOwner(@Param("id") Long id, @Param("ownerId") Long ownerId);

    Optional<Order> findByIdAndOwnerId(Long id, Long ownerId);

    Optional<Order> findBySeatIdAndOwnerId(Long seatId, Long ownerId);
}
