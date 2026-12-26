package com.ticketflash.notification.service;

import com.ticketflash.notification.event.SeatSold;
import com.ticketflash.notification.repository.NotificationRepository;
import com.ticketflash.notification.repository.ProcessedEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Confirme l'achat au client. L'envoi est simule par une ligne de journal. */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final ProcessedEventRepository processedEvents;

    public NotificationService(NotificationRepository notifications, ProcessedEventRepository processedEvents) {
        this.notifications = notifications;
        this.processedEvents = processedEvents;
    }

    @Transactional
    public void confirmSale(String eventId, SeatSold sale) {
        if (!processedEvents.isNew(eventId)) {
            return;
        }
        String message = "Votre place " + sale.seatId() + " est confirmee (reservation " + sale.bookingId() + ")";
        notifications.add(sale.bookingId(), sale.userId(), message);
        log.info("E-mail simule a {} : {}", sale.userId(), message);
    }
}
