package com.ticketflash.notification.event;

/** Recu de booking : la place est vendue, definitivement. */
public record SeatSold(Long bookingId, Long showId, Long seatId, long seatVersion, String userId) {
}
