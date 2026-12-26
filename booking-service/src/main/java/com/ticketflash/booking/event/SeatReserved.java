package com.ticketflash.booking.event;

import java.math.BigDecimal;
import java.time.Instant;

/** Publie par booking : la place est bloquee. */
public record SeatReserved(Long bookingId, Long showId, Long seatId, long seatVersion,
                           String userId, BigDecimal amount, Instant expiresAt) {
}
