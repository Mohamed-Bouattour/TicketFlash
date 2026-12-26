package com.ticketflash.payment.service;

import com.ticketflash.payment.entity.Payment;
import com.ticketflash.payment.entity.PaymentStatus;
import com.ticketflash.payment.provider.ProviderClient;
import com.ticketflash.payment.provider.ProviderStatus;
import jakarta.annotation.PreDestroy;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Appelle le prestataire en arriere-plan. Le travail a faire est lu en base : rien n'est perdu si on redemarre. */
@Component
public class PaymentWorker {

    private static final Logger log = LoggerFactory.getLogger(PaymentWorker.class);

    private final PaymentService service;
    private final ProviderClient provider;
    private final ExecutorService pool;
    private final Semaphore freeSlots; // limite les appels simultanes

    public PaymentWorker(PaymentService service, ProviderClient provider,
                         @Value("${ticketflash.provider.max-calls}") int maxCalls) {
        this.service = service;
        this.provider = provider;
        this.pool = Executors.newFixedThreadPool(maxCalls);
        this.freeSlots = new Semaphore(maxCalls);
    }

    @Scheduled(fixedDelayString = "${ticketflash.worker-delay}")
    public void startDuePayments() {
        int free = freeSlots.availablePermits();
        if (free == 0) {
            return;
        }
        for (Long bookingId : service.findDue(free)) {
            Optional<Payment> payment = service.claim(bookingId);
            if (payment.isPresent()) {
                freeSlots.acquireUninterruptibly();
                pool.submit(() -> {
                    try {
                        process(payment.get());
                    } finally {
                        freeSlots.release();
                    }
                });
            }
        }
    }

    void process(Payment payment) {
        Long bookingId = payment.getBookingId();
        try {
            if (payment.getStatus() == PaymentStatus.REFUND_PENDING) {
                service.refundAnswered(bookingId, provider.refund(bookingId));
            } else {
                service.chargeAnswered(bookingId, charge(payment));
            }
        } catch (RuntimeException e) {
            log.warn("Paiement {} : resultat inconnu, verification plus tard ({})", bookingId, e.toString());
            service.noAnswer(bookingId, e.getClass().getSimpleName());
        }
    }

    /** Apres un premier essai sans reponse, on verifie d'abord : l'argent est peut-etre deja pris. */
    private ProviderStatus charge(Payment payment) {
        if (payment.getAttempts() > 1) {
            Optional<ProviderStatus> known = provider.find(payment.getBookingId());
            if (known.isPresent()) {
                return known.get();
            }
        }
        return provider.charge(payment.getBookingId(), payment.getAmount());
    }

    @PreDestroy
    void stop() {
        pool.shutdown();
    }
}
