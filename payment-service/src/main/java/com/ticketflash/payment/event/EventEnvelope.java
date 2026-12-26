package com.ticketflash.payment.event;

import java.time.Instant;

/** Enveloppe commune des evenements. eventId identifie le message, pas le spectacle. */
public record EventEnvelope<T>(String eventId, String type, int version, Instant occurredAt, T payload) {
}
