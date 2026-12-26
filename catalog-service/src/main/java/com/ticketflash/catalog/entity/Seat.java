package com.ticketflash.catalog.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;

/** Disponibilite affichee d'une place. */
@Entity
public class Seat {

    @Id
    private Long id;
    private Long showId;
    private String label;
    @Enumerated(EnumType.STRING)
    private SeatStatus status;
    private long seatVersion;

    protected Seat() {
    }

    public Long getId() { return id; }
    public String getLabel() { return label; }
    public SeatStatus getStatus() { return status; }
}
