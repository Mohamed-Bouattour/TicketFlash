package com.ticketflash.booking.dto;

import jakarta.validation.constraints.NotNull;

/** Une seule place par reservation. Le prix n'est jamais envoye par le client. */
public record BookingRequest(@NotNull Long seatId) {
}
