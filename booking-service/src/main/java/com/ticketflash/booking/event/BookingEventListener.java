package com.ticketflash.booking.event;

import com.ticketflash.booking.config.RabbitConfig;
import com.ticketflash.booking.service.BookingService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Entree asynchrone du service : transmet au Service, sans regle metier. */
@Component
public class BookingEventListener {

    private final BookingService service;

    public BookingEventListener(BookingService service) {
        this.service = service;
    }

    @RabbitListener(queues = RabbitConfig.SHOW_PUBLISHED)
    public void onShowPublished(EventEnvelope<ShowPublished> event) {
        service.openSale(event.eventId(), event.payload());
    }

    @RabbitListener(queues = RabbitConfig.PAYMENT_COMPLETED)
    public void onPaymentCompleted(EventEnvelope<PaymentCompleted> event) {
        service.confirm(event.eventId(), event.payload());
    }

    @RabbitListener(queues = RabbitConfig.PAYMENT_FAILED)
    public void onPaymentFailed(EventEnvelope<PaymentFailed> event) {
        service.cancelAfterPaymentFailure(event.eventId(), event.payload());
    }
}
