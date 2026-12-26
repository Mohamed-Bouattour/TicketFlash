package com.ticketflash.catalog.repository;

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

    public void insertAvailable(Long showId, List<String> labels) {
        jdbc.batchUpdate("INSERT INTO seat (show_id, label, status, seat_version) VALUES (?, ?, 'AVAILABLE', 0)",
                labels.stream().map(label -> new Object[] {showId, label}).toList());
    }
}
