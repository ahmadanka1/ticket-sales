package com.ahmadanka.ticket_sales.repository;

import com.ahmadanka.ticket_sales.dto.SeatResponse;
import com.ahmadanka.ticket_sales.model.Seat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    @Query("select new com.ahmadanka.ticket_sales.dto.SeatResponse(s.id, s.label, s.status) " +
            "from Seat s where s.event.id = :eventId and s.status = 'FREE' order by s.label")
    List<SeatResponse> findFreeByEventId(@Param("eventId") Long eventId);

}
