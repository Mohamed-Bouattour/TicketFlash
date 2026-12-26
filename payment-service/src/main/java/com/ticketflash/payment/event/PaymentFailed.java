package com.ticketflash.payment.event;

/** Publie par payment : paiement refuse. */
public record PaymentFailed(Long bookingId, String reason) {
}
