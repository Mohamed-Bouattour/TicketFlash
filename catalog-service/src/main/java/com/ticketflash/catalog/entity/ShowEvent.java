package com.ticketflash.catalog.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.math.BigDecimal;
import java.time.Instant;

/** Un concert ou un match. */
@Entity
public class ShowEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String title;
    private String venue;
    private Instant startsAt;
    private BigDecimal price;

    protected ShowEvent() {
    }

    public ShowEvent(String title, String venue, Instant startsAt, BigDecimal price) {
        this.title = title;
        this.venue = venue;
        this.startsAt = startsAt;
        this.price = price;
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getVenue() { return venue; }
    public Instant getStartsAt() { return startsAt; }
    public BigDecimal getPrice() { return price; }
}
