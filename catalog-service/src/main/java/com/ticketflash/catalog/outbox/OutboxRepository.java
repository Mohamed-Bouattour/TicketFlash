package com.ticketflash.catalog.outbox;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {

    /** SKIP LOCKED : deux instances du service ne prennent jamais les memes lignes. */
    @Query(nativeQuery = true, value = """
            SELECT * FROM outbox_event WHERE sent_at IS NULL
            ORDER BY id LIMIT 100 FOR UPDATE SKIP LOCKED""")
    List<OutboxEvent> lockPending();
}
