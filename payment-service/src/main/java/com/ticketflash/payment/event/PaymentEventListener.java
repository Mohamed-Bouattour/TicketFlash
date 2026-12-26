package com.ticketflash.payment.event;

import com.ticketflash.payment.config.RabbitConfig;
import com.ticketflash.payment.service.PaymentService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Entree asynchrone du service : transmet au Service, sans regle metier. */
@Component
public class PaymentEventListener {

    private final PaymentService service;

    public PaymentEventListener(PaymentService service) {
        this.service = service;
    }

    @RabbitListener(queues = RabbitConfig.SEAT_RESERVED)
    public void onReserved(EventEnvelope<SeatReserved> event) {
        service.registerReservation(event.eventId(), event.payload());
    }

    @RabbitListener(queues = RabbitConfig.SEAT_RELEASED)
    public void onReleased(EventEnvelope<SeatReleased> event) {
        service.registerRelease(event.eventId(), event.payload());
    }
}
