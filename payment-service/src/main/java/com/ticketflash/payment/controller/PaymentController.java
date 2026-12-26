package com.ticketflash.payment.controller;

import com.ticketflash.payment.dto.PaymentRequest;
import com.ticketflash.payment.dto.PaymentResponse;
import com.ticketflash.payment.service.PaymentService;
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
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    /** 202 : demande acceptee, le resultat se lit ensuite avec GET. */
    @PostMapping
    public ResponseEntity<PaymentResponse> pay(@RequestHeader("X-User-Id") String userId,
                                               @RequestHeader("Idempotency-Key") String idempotencyKey,
                                               @Valid @RequestBody PaymentRequest request) {
        PaymentResponse payment = service.request(userId, idempotencyKey, request.bookingId());
        return ResponseEntity.accepted().location(URI.create("/api/payments/" + payment.bookingId())).body(payment);
    }

    @GetMapping("/{bookingId}")
    public PaymentResponse get(@RequestHeader("X-User-Id") String userId, @PathVariable Long bookingId) {
        return service.get(userId, bookingId);
    }
}
