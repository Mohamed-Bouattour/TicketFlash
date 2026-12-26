package com.ticketflash.booking.dto;

import com.ticketflash.booking.entity.Booking;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record BookingResponse(Long id, Long showId, Long seatId, BigDecimal amount, String status,
                              Instant expiresAt, List<AuditEntry> history) {

    public static BookingResponse of(Booking b, List<AuditEntry> history) {
        return new BookingResponse(b.getId(), b.getShowId(), b.getSeatId(), b.getAmount(),
                b.getStatus().name(), b.getExpiresAt(), history);
    }
}
