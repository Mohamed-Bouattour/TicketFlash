package com.ticketflash.booking.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.Instant;

/** Une reservation = un client et une seule place. */
@Entity
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long seatId;
    private Long showId;
    private String userId;
    private BigDecimal amount;
    @Enumerated(EnumType.STRING)
    private BookingStatus status;
    private String idempotencyKey;
    private Instant createdAt;
    private Instant expiresAt;

    protected Booking() {
    }

    public Booking(Seat seat, String userId, String idempotencyKey, Instant createdAt, Instant expiresAt) {
        this.seatId = seat.getId();
        this.showId = seat.getShowId();
        this.amount = seat.getPrice();
        this.userId = userId;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.status = BookingStatus.HELD;
    }

    public void setStatus(BookingStatus status) { this.status = status; }

    public Long getId() { return id; }
    public Long getSeatId() { return seatId; }
    public Long getShowId() { return showId; }
    public String getUserId() { return userId; }
    public BigDecimal getAmount() { return amount; }
    public BookingStatus getStatus() { return status; }
    public Instant getExpiresAt() { return expiresAt; }
}
