package com.ticketflash.booking.outbox;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

/** Un evenement en attente d'envoi. sentAt reste vide tant que RabbitMQ n'a pas confirme. */
@Entity
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String eventId;
    private String routingKey;
    private String body;
    private Instant createdAt;
    private Instant sentAt;

    protected OutboxEvent() {
    }

    public OutboxEvent(String eventId, String routingKey, String body, Instant createdAt) {
        this.eventId = eventId;
        this.routingKey = routingKey;
        this.body = body;
        this.createdAt = createdAt;
    }

    public void markSent(Instant when) {
        this.sentAt = when;
    }

    public String getEventId() { return eventId; }
    public String getRoutingKey() { return routingKey; }
    public String getBody() { return body; }
}
