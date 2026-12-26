package com.ticketflash.payment.dto;

import com.ticketflash.payment.entity.Payment;
import java.math.BigDecimal;
import java.util.List;

public record PaymentResponse(Long bookingId, BigDecimal amount, String status, List<AuditEntry> history) {

    public static PaymentResponse of(Payment p, List<AuditEntry> history) {
        return new PaymentResponse(p.getBookingId(), p.getAmount(), p.getStatus().name(), history);
    }
}
