package com.ticketflash.catalog.dto;

import com.ticketflash.catalog.entity.ShowEvent;
import java.math.BigDecimal;
import java.time.Instant;

public record ShowResponse(Long id, String title, String venue, Instant startsAt, BigDecimal price) {

    public static ShowResponse of(ShowEvent s) {
        return new ShowResponse(s.getId(), s.getTitle(), s.getVenue(), s.getStartsAt(), s.getPrice());
    }
}
