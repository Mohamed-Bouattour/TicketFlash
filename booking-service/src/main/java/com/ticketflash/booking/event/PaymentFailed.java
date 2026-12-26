package com.ticketflash.booking.event;

/** Recu de payment : paiement refuse. */
public record PaymentFailed(Long bookingId, String reason) {
}
