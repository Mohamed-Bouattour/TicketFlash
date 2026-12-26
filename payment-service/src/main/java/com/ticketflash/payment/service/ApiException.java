package com.ticketflash.payment.service;

import org.springframework.http.HttpStatus;

/** Regle metier violee, avec le code HTTP a renvoyer. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String title;

    public ApiException(HttpStatus status, String title, String detail) {
        super(detail);
        this.status = status;
        this.title = title;
    }

    public HttpStatus getStatus() { return status; }
    public String getTitle() { return title; }
}
