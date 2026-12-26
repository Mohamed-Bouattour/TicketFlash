package com.ticketflash.booking.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Libere les places dont le blocage est termine. Une transaction par reservation. */
@Component
public class ExpirationJob {

    private static final Logger log = LoggerFactory.getLogger(ExpirationJob.class);
    private final BookingService service;

    public ExpirationJob(BookingService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${ticketflash.expiration-delay}", initialDelayString = "${ticketflash.expiration-delay}")
    public void releaseExpired() {
        for (Long id : service.findExpiredIds()) {
            try {
                service.expire(id);
            } catch (RuntimeException e) {
                log.warn("Expiration de la reservation {} reportee : {}", id, e.toString());
            }
        }
    }
}
