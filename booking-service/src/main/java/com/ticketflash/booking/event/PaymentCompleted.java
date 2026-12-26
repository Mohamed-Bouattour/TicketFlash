package com.ticketflash.booking.event;

import java.math.BigDecimal;

/** Recu de payment : l'argent est encaisse (la place n'est pas encore vendue). */
public record PaymentCompleted(Long bookingId, BigDecimal amount) {
}
