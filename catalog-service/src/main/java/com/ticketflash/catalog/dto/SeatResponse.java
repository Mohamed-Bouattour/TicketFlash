package com.ticketflash.catalog.dto;

import com.ticketflash.catalog.entity.Seat;

public record SeatResponse(Long id, String label, String status) {

    public static SeatResponse of(Seat s) {
        return new SeatResponse(s.getId(), s.getLabel(), s.getStatus().name());
    }
}
