package com.ticketflash.payment.dto;

import jakarta.validation.constraints.NotNull;

/** Pas de montant : payment l'a recu de booking. */
public record PaymentRequest(@NotNull Long bookingId) {
}
