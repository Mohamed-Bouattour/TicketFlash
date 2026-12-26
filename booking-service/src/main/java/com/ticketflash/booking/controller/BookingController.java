package com.ticketflash.booking.controller;

import com.ticketflash.booking.dto.BookingRequest;
import com.ticketflash.booking.dto.BookingResponse;
import com.ticketflash.booking.service.BookingService;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** X-User-Id est ajoute par la gateway a partir du JWT verifie. */
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<BookingResponse> reserve(@RequestHeader("X-User-Id") String userId,
                                                   @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                   @Valid @RequestBody BookingRequest request) {
        BookingResponse booking = service.reserve(userId, idempotencyKey, request.seatId());
        return ResponseEntity.created(URI.create("/api/bookings/" + booking.id())).body(booking);
    }

    @GetMapping("/{id}")
    public BookingResponse get(@RequestHeader("X-User-Id") String userId, @PathVariable Long id) {
        return service.get(userId, id);
    }
}
