package com.ticketflash.booking.outbox;

import com.ticketflash.booking.event.EventEnvelope;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Enregistre un evenement en base, dans la transaction du metier : les deux reussissent, ou aucun. */
@Component
public class Outbox {

    private final OutboxRepository repository;
    private final ObjectMapper json;

    public Outbox(OutboxRepository repository, ObjectMapper json) {
        this.repository = repository;
        this.json = json;
    }

    // MANDATORY : refuse d'etre appele en dehors d'une transaction
    @Transactional(propagation = Propagation.MANDATORY)
    public void add(String type, String routingKey, Object payload) {
        String eventId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        try {
            String body = json.writeValueAsString(new EventEnvelope<>(eventId, type, 1, now, payload));
            repository.save(new OutboxEvent(eventId, routingKey, body, now));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Evenement impossible a convertir en JSON", e);
        }
    }
}
