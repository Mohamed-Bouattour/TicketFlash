package com.ticketflash.notification.event;

import com.ticketflash.notification.config.RabbitConfig;
import com.ticketflash.notification.service.NotificationService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** N'ecoute que SeatSold : un paiement reussi ne veut pas dire que la place est vendue. */
@Component
public class NotificationEventListener {

    private final NotificationService service;

    public NotificationEventListener(NotificationService service) {
        this.service = service;
    }

    @RabbitListener(queues = RabbitConfig.SEAT_SOLD)
    public void onSold(EventEnvelope<SeatSold> event) {
        service.confirmSale(event.eventId(), event.payload());
    }
}
