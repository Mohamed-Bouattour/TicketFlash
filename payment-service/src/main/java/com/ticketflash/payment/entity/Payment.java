package com.ticketflash.payment.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.Instant;

/** Le paiement d'une reservation. */
@Entity
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long bookingId;
    private String userId;
    private BigDecimal amount;
    @Enumerated(EnumType.STRING)
    private PaymentStatus status;
    private boolean released;
    private Instant expiresAt;
    private String idempotencyKey;
    private int attempts;
    private Instant nextAttemptAt;

    protected Payment() {
    }

    /** SeatReserved recu : on connait enfin le client, le montant et la limite. */
    public void describe(String userId, BigDecimal amount, Instant expiresAt) {
        this.userId = userId;
        this.amount = amount;
        this.expiresAt = expiresAt;
    }

    /** Le prestataire sera appele des que possible par PaymentWorker. */
    public void scheduleNow(PaymentStatus status) {
        this.status = status;
        this.nextAttemptAt = Instant.now();
    }

    public void setStatus(PaymentStatus status) { this.status = status; }
    public void setNextAttemptAt(Instant when) { this.nextAttemptAt = when; }
    public void setIdempotencyKey(String key) { this.idempotencyKey = key; }
    public void markReleased() { this.released = true; }

    public Long getBookingId() { return bookingId; }
    public String getUserId() { return userId; }
    public BigDecimal getAmount() { return amount; }
    public PaymentStatus getStatus() { return status; }
    public boolean isReleased() { return released; }
    public Instant getExpiresAt() { return expiresAt; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public int getAttempts() { return attempts; }
}
