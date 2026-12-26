package com.ticketflash.payment.entity;

public enum PaymentStatus {
    EXPECTED,         // ligne creee, SeatReserved pas encore recu
    AWAITING_CLIENT,  // reservation connue, le client n'a pas encore paye
    PENDING,          // demande acceptee, resultat du prestataire inconnu
    COMPLETED,        // encaisse
    FAILED,           // refuse
    REFUND_PENDING,   // place liberee : a rembourser ou annuler chez le prestataire
    REFUNDED,         // rembourse
    CANCELLED         // place liberee sans encaissement
}
