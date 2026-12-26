package com.ticketflash.catalog.event;

import com.ticketflash.catalog.config.RabbitConfig;
import com.ticketflash.catalog.entity.SeatStatus;
import com.ticketflash.catalog.service.CatalogService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** Met a jour l'affichage. N'ecoute jamais PaymentCompleted : un paiement reussi ne veut pas dire vendu. */
@Component
public class CatalogEventListener {

    private final CatalogService service;

    public CatalogEventListener(CatalogService service) {
        this.service = service;
    }

    @RabbitListener(queues = RabbitConfig.SEAT_RESERVED)
    public void onReserved(EventEnvelope<SeatReserved> event) {
        SeatReserved seat = event.payload();
        service.updateSeat(event.eventId(), seat.seatId(), SeatStatus.HELD, seat.seatVersion());
    }

    @RabbitListener(queues = RabbitConfig.SEAT_RELEASED)
    public void onReleased(EventEnvelope<SeatReleased> event) {
        SeatReleased seat = event.payload();
        service.updateSeat(event.eventId(), seat.seatId(), SeatStatus.AVAILABLE, seat.seatVersion());
    }

    @RabbitListener(queues = RabbitConfig.SEAT_SOLD)
    public void onSold(EventEnvelope<SeatSold> event) {
        SeatSold seat = event.payload();
        service.updateSeat(event.eventId(), seat.seatId(), SeatStatus.SOLD, seat.seatVersion());
    }
}
