package com.ticketflash.booking.repository;

import com.ticketflash.booking.dto.AuditEntry;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Journal des etapes d'achat : on ajoute, on lit, on ne modifie jamais. */
@Repository
public class AuditRepository {

    private final JdbcTemplate jdbc;

    public AuditRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void add(String userId, String action, Long bookingId, String detail) {
        jdbc.update("INSERT INTO audit_log (at, user_id, action, booking_id, detail) VALUES (?, ?, ?, ?, ?)",
                Timestamp.from(Instant.now()), userId, action, bookingId, detail);
    }

    public List<AuditEntry> history(Long bookingId) {
        return jdbc.query("SELECT at, user_id, action, detail FROM audit_log WHERE booking_id = ? ORDER BY id",
                (row, n) -> new AuditEntry(row.getTimestamp("at").toInstant(), row.getString("user_id"),
                        row.getString("action"), row.getString("detail")),
                bookingId);
    }
}
