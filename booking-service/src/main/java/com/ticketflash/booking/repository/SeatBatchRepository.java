package com.ticketflash.booking.repository;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Insertion groupee : un spectacle peut avoir plus de 2 000 places. */
@Repository
public class SeatBatchRepository {

    private final JdbcTemplate jdbc;

    public SeatBatchRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insertAvailable(Long showId, BigDecimal price, List<Long> seatIds) {
        jdbc.batchUpdate("INSERT INTO seat (id, show_id, price, status, seat_version) VALUES (?, ?, ?, 'AVAILABLE', 0)",
                seatIds.stream().map(id -> new Object[] {id, showId, price}).toList());
    }
}
