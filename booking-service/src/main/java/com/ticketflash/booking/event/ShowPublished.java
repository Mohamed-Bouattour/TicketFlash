package com.ticketflash.booking.event;

import java.math.BigDecimal;
import java.util.List;

/** Recu de catalog : les places a mettre en vente et leur prix. */
public record ShowPublished(Long showId, BigDecimal price, List<Long> seatIds) {
}
