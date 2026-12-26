package com.ticketflash.booking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import java.math.BigDecimal;

/** Une place. Son statut change uniquement par les UPDATE conditionnels de SeatRepository. */
@Entity
public class Seat {

    @Id
    private Long id;
    private Long showId;
    private BigDecimal price;
    @Enumerated(EnumType.STRING)
    private SeatStatus status;
    private Long bookingId;
    private long seatVersion;

    protected Seat() {
    }

    public Long getId() { return id; }
    public Long getShowId() { return showId; }
    public BigDecimal getPrice() { return price; }
    public SeatStatus getStatus() { return status; }
    public Long getBookingId() { return bookingId; }
    public long getSeatVersion() { return seatVersion; }
}
