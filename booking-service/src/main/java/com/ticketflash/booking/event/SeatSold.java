package com.ticketflash.booking.event;

/** Publie par booking : la place est vendue, definitivement. */
public record SeatSold(Long bookingId, Long showId, Long seatId, long seatVersion, String userId) {
}
