package com.ticketflash.booking.dto;

import java.time.Instant;

/** Une ligne du journal : quand, qui, quoi. */
public record AuditEntry(Instant at, String userId, String action, String detail) {
}
