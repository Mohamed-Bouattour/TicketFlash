package com.ticketflash.notification.repository;

import java.sql.Timestamp;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

/** Bloque les doublons grace a la cle primaire event_id. */
@Repository
public class ProcessedEventRepository {

    private final JdbcTemplate jdbc;

    public ProcessedEventRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Vrai la premiere fois, faux si l'evenement est deja connu. A appeler dans la transaction du traitement. */
    public boolean isNew(String eventId) {
        if (!StringUtils.hasText(eventId)) {
            throw new IllegalArgumentException("eventId obligatoire");
        }
        return jdbc.update("INSERT IGNORE INTO processed_event (event_id, processed_at) VALUES (?, ?)",
                eventId, Timestamp.from(Instant.now())) == 1;
    }
}
