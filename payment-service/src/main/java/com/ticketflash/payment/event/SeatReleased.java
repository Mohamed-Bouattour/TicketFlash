package com.ticketflash.payment.event;

/** Recu de booking : la place est de nouveau libre. */
public record SeatReleased(Long bookingId, Long showId, Long seatId, long seatVersion, String reason) {
}
