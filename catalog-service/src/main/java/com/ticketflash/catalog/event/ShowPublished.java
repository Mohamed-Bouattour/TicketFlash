package com.ticketflash.catalog.event;

import java.math.BigDecimal;
import java.util.List;

/** Publie par catalog : les places a mettre en vente et leur prix. */
public record ShowPublished(Long showId, BigDecimal price, List<Long> seatIds) {
}
