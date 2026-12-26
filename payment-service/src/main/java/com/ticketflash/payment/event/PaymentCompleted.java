package com.ticketflash.payment.event;

import java.math.BigDecimal;

/** Publie par payment : l'argent est encaisse (la place n'est pas encore vendue). */
public record PaymentCompleted(Long bookingId, BigDecimal amount) {
}
