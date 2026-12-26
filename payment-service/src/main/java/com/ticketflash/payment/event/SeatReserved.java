package com.ticketflash.payment.event;

import java.math.BigDecimal;
import java.time.Instant;

/** Recu de booking : la place est bloquee. */
public record SeatReserved(Long bookingId, Long showId, Long seatId, long seatVersion,
                           String userId, BigDecimal amount, Instant expiresAt) {
}
