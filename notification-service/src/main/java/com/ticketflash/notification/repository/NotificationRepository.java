package com.ticketflash.notification.repository;

import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationRepository {

    private final JdbcTemplate jdbc;

    public NotificationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void add(Long bookingId, String userId, String message) {
        jdbc.update("INSERT INTO notification (booking_id, user_id, message, sent_at) VALUES (?, ?, ?, ?)",
                bookingId, userId, message, Timestamp.from(Instant.now()));
    }
}
