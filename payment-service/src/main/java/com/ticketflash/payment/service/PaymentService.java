package com.ticketflash.payment.service;

import com.ticketflash.payment.dto.PaymentResponse;
import com.ticketflash.payment.entity.Payment;
import com.ticketflash.payment.entity.PaymentStatus;
import com.ticketflash.payment.event.PaymentCompleted;
import com.ticketflash.payment.event.PaymentFailed;
import com.ticketflash.payment.event.SeatReleased;
import com.ticketflash.payment.event.SeatReserved;
import com.ticketflash.payment.outbox.Outbox;
import com.ticketflash.payment.provider.ProviderStatus;
import com.ticketflash.payment.repository.AuditRepository;
import com.ticketflash.payment.repository.PaymentRepository;
import com.ticketflash.payment.repository.ProcessedEventRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regles du paiement. Chaque changement verrouille d'abord la ligne du paiement.
 * Aucun appel au prestataire ici : une transaction ne doit pas rester ouverte pendant 8 s.
 */
@Service
public class PaymentService {

    /** Temps laisse a une instance pour finir (2 appels de 12 s au pire). */
    private static final Duration CLAIM = Duration.ofSeconds(30);

    private final PaymentRepository payments;
    private final ProcessedEventRepository processedEvents;
    private final AuditRepository audit;
    private final Outbox outbox;
    private final Duration retryDelay;

    public PaymentService(PaymentRepository payments, ProcessedEventRepository processedEvents, AuditRepository audit,
                          Outbox outbox, @Value("${ticketflash.retry-delay}") Duration retryDelay) {
        this.payments = payments;
        this.processedEvents = processedEvents;
        this.audit = audit;
        this.outbox = outbox;
        this.retryDelay = retryDelay;
    }

    // ---------- Evenements de booking ----------

    @Transactional
    public void registerReservation(String eventId, SeatReserved reservation) {
        if (reservation.amount() == null || reservation.amount().signum() <= 0) {
            throw new IllegalArgumentException("Montant invalide : " + reservation.amount());
        }
        if (!processedEvents.isNew(eventId)) {
            return;
        }
        Payment payment = lockOrCreate(reservation.bookingId());
        payment.describe(reservation.userId(), reservation.amount(), reservation.expiresAt());
        // La place a peut-etre deja ete liberee (messages arrives dans le desordre)
        payment.setStatus(payment.isReleased() ? PaymentStatus.CANCELLED : PaymentStatus.AWAITING_CLIENT);
        trace(payment, "RESERVATION_RECEIVED", payment.getAmount() + " EUR");
    }

    /** Place liberee : rembourser si l'argent est pris, ou s'il l'est peut-etre. */
    @Transactional
    public void registerRelease(String eventId, SeatReleased release) {
        if (!processedEvents.isNew(eventId)) {
            return;
        }
        Payment payment = lockOrCreate(release.bookingId());
        payment.markReleased();
        switch (payment.getStatus()) {
            case AWAITING_CLIENT -> payment.setStatus(PaymentStatus.CANCELLED);
            case PENDING, COMPLETED -> {
                payment.scheduleNow(PaymentStatus.REFUND_PENDING);
                trace(payment, "REFUND_REQUESTED", release.reason());
            }
            default -> { } // EXPECTED : la trace "released" suffit ; les autres etats sont finaux
        }
    }

    // ---------- API ----------

    @Transactional
    public PaymentResponse request(String userId, String idempotencyKey, Long bookingId) {
        Payment payment = payments.lockByBookingId(bookingId)
                .filter(p -> p.getStatus() != PaymentStatus.EXPECTED)
                .orElseThrow(() -> conflict("Reservation pas encore connue, reessayez dans un instant"));
        if (!userId.equals(payment.getUserId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Acces interdit", "Cette reservation n'est pas la votre");
        }
        if (idempotencyKey.equals(payment.getIdempotencyKey())) {
            return response(payment); // requete rejouee : meme reponse, aucun second paiement
        }
        if (payment.getStatus() != PaymentStatus.AWAITING_CLIENT) {
            throw conflict("Paiement impossible, etat actuel : " + payment.getStatus());
        }
        if (!payment.getExpiresAt().isAfter(Instant.now())) {
            throw conflict("Reservation expiree");
        }
        payment.setIdempotencyKey(idempotencyKey);
        payment.scheduleNow(PaymentStatus.PENDING);
        trace(payment, "PAYMENT_REQUESTED", null);
        return response(payment);
    }

    @Transactional(readOnly = true)
    public PaymentResponse get(String userId, Long bookingId) {
        return payments.findByBookingId(bookingId).filter(p -> userId.equals(p.getUserId())).map(this::response)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Paiement introuvable",
                        "Aucun paiement pour la reservation " + bookingId));
    }

    // ---------- Appels au prestataire, pilotes par PaymentWorker ----------

    @Transactional(readOnly = true)
    public List<Long> findDue(int max) {
        return payments.findDue(Instant.now(), max);
    }

    /** Vide si une autre instance a deja pris ce paiement. */
    @Transactional
    public Optional<Payment> claim(Long bookingId) {
        Instant now = Instant.now();
        if (payments.claim(bookingId, now, now.plus(CLAIM)) == 0) {
            return Optional.empty();
        }
        return payments.lockByBookingId(bookingId);
    }

    @Transactional
    public void chargeAnswered(Long bookingId, ProviderStatus answer) {
        Payment payment = payments.lockByBookingId(bookingId).orElseThrow();
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return; // place liberee entre-temps : le remboursement est deja programme
        }
        if (answer == ProviderStatus.SUCCEEDED) {
            payment.setStatus(PaymentStatus.COMPLETED);
            trace(payment, "PAYMENT_COMPLETED", payment.getAmount() + " EUR");
            outbox.add("PaymentCompleted", "payment.completed", new PaymentCompleted(bookingId, payment.getAmount()));
        } else {
            payment.setStatus(PaymentStatus.FAILED);
            trace(payment, "PAYMENT_FAILED", answer.name());
            outbox.add("PaymentFailed", "payment.failed", new PaymentFailed(bookingId, answer.name()));
        }
    }

    @Transactional
    public void refundAnswered(Long bookingId, ProviderStatus answer) {
        Payment payment = payments.lockByBookingId(bookingId).orElseThrow();
        payment.setStatus(answer == ProviderStatus.REFUNDED ? PaymentStatus.REFUNDED : PaymentStatus.CANCELLED);
        trace(payment, payment.getStatus() == PaymentStatus.REFUNDED ? "REFUNDED" : "PAYMENT_CANCELLED", answer.name());
    }

    /** Timeout, panne ou circuit ouvert : on ne sait pas, donc l'etat ne change pas et on reessaie. */
    @Transactional
    public void noAnswer(Long bookingId, String cause) {
        Payment payment = payments.lockByBookingId(bookingId).orElseThrow();
        payment.setNextAttemptAt(Instant.now().plus(retryDelay));
        if (payment.getAttempts() == 1) { // une seule ligne de journal, meme si la panne dure
            trace(payment, "PROVIDER_NO_ANSWER", cause);
        }
    }

    // ---------- Outils ----------

    private Payment lockOrCreate(Long bookingId) {
        payments.createIfAbsent(bookingId);
        return payments.lockByBookingId(bookingId).orElseThrow();
    }

    private void trace(Payment payment, String action, String detail) {
        audit.add(payment.getUserId(), action, payment.getBookingId(), detail);
    }

    private PaymentResponse response(Payment payment) {
        return PaymentResponse.of(payment, audit.history(payment.getBookingId()));
    }

    private static ApiException conflict(String detail) {
        return new ApiException(HttpStatus.CONFLICT, "Paiement refuse", detail);
    }
}
