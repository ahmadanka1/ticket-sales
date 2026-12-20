package com.ahmadanka.ticket_sales.repository;

import com.ahmadanka.ticket_sales.dto.SeatResponse;
import com.ahmadanka.ticket_sales.model.Seat;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    @Query("select new com.ahmadanka.ticket_sales.dto.SeatResponse(s.id, s.label, s.status) " +
            "from Seat s where s.event.id = :eventId and s.status = 'FREE' and s.label > :after " +
            "order by s.label")
    List<SeatResponse> findFreeByEventId(@Param("eventId") Long eventId,
                                         @Param("after") String after,
                                         Pageable pageable);

    @Modifying
    @Query("update Seat s set s.status = 'RESERVED' " +
            "where s.id = :seatId and s.event.id = :eventId and s.status = 'FREE'")
    int reserveIfFree(@Param("seatId") Long seatId, @Param("eventId") Long eventId);

    boolean existsByIdAndEventId(Long id, Long eventId);

    @Modifying
    @Query("update Seat s set s.status = 'FREE' where s.id = :seatId")
    int release(@Param("seatId") Long seatId);
}
