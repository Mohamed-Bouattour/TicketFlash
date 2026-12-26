package com.ticketflash.booking.service;

import com.ticketflash.booking.dto.BookingResponse;
import com.ticketflash.booking.entity.Booking;
import com.ticketflash.booking.entity.BookingStatus;
import com.ticketflash.booking.entity.Seat;
import com.ticketflash.booking.event.PaymentCompleted;
import com.ticketflash.booking.event.PaymentFailed;
import com.ticketflash.booking.event.SeatReleased;
import com.ticketflash.booking.event.SeatReserved;
import com.ticketflash.booking.event.SeatSold;
import com.ticketflash.booking.event.ShowPublished;
import com.ticketflash.booking.outbox.Outbox;
import com.ticketflash.booking.repository.AuditRepository;
import com.ticketflash.booking.repository.BookingRepository;
import com.ticketflash.booking.repository.ProcessedEventRepository;
import com.ticketflash.booking.repository.SeatBatchRepository;
import com.ticketflash.booking.repository.SeatRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Toutes les regles sur les places. Chaque methode publique = une transaction. */
@Service
public class BookingService {

    private final SeatRepository seats;
    private final SeatBatchRepository seatBatch;
    private final BookingRepository bookings;
    private final ProcessedEventRepository processedEvents;
    private final AuditRepository audit;
    private final Outbox outbox;
    private final Duration holdDuration;

    public BookingService(SeatRepository seats, SeatBatchRepository seatBatch, BookingRepository bookings,
                          ProcessedEventRepository processedEvents, AuditRepository audit, Outbox outbox,
                          @Value("${ticketflash.hold-duration}") Duration holdDuration) {
        this.seats = seats;
        this.seatBatch = seatBatch;
        this.bookings = bookings;
        this.processedEvents = processedEvents;
        this.audit = audit;
        this.outbox = outbox;
        this.holdDuration = holdDuration;
    }

    /** Mise en vente : booking recoit les places et leur prix. */
    @Transactional
    public void openSale(String eventId, ShowPublished show) {
        if (!processedEvents.isNew(eventId)) {
            return;
        }
        if (show.price() == null || show.price().signum() <= 0) {
            throw new IllegalArgumentException("Prix invalide : " + show.price());
        }
        seatBatch.insertAvailable(show.showId(), show.price(), show.seatIds());
    }

    @Transactional
    public BookingResponse reserve(String userId, String idempotencyKey, Long seatId) {
        // Meme cle : le client rejoue sa requete, on renvoie la premiere reponse
        Optional<Booking> alreadyDone = bookings.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
        if (alreadyDone.isPresent()) {
            return replay(alreadyDone.get(), seatId);
        }
        Seat seat = seats.findById(seatId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "Place introuvable", "Place " + seatId + " inconnue"));

        Instant now = Instant.now();
        Instant expiresAt = now.plus(holdDuration);
        Booking booking = insert(new Booking(seat, userId, idempotencyKey, now, expiresAt));

        // 0 ligne modifiee : un autre client a gagne. L'exception annule aussi l'INSERT ci-dessus.
        if (seats.hold(seatId, booking.getId(), expiresAt) == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "Place indisponible", "La place " + seatId + " est deja prise");
        }
        audit.add(userId, "SEAT_HELD", booking.getId(), "place " + seatId + " jusqu'a " + expiresAt);
        outbox.add("SeatReserved", "seat.reserved", new SeatReserved(booking.getId(), booking.getShowId(), seatId,
                versionOf(seatId), userId, booking.getAmount(), expiresAt));
        return BookingResponse.of(booking, audit.history(booking.getId()));
    }

    @Transactional(readOnly = true)
    public BookingResponse get(String userId, Long id) {
        // Meme reponse si la reservation appartient a un autre : on ne revele pas qu'elle existe
        Booking booking = bookings.findById(id).filter(b -> b.getUserId().equals(userId)).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "Reservation introuvable", "Reservation " + id + " inconnue"));
        return BookingResponse.of(booking, audit.history(id));
    }

    /** Paiement reussi : vendre, seulement si la place est encore bloquee pour ce client. */
    @Transactional
    public void confirm(String eventId, PaymentCompleted payment) {
        if (!processedEvents.isNew(eventId)) {
            return;
        }
        Booking booking = find(payment.bookingId());
        Long seatId = booking.getSeatId();
        if (seats.sell(seatId, booking.getId(), Instant.now()) == 1) {
            changeStatus(booking.getId(), BookingStatus.CONFIRMED);
            audit.add(booking.getUserId(), "SEAT_SOLD", booking.getId(), "place " + seatId);
            outbox.add("SeatSold", "seat.sold", new SeatSold(booking.getId(), booking.getShowId(), seatId,
                    versionOf(seatId), booking.getUserId()));
        } else {
            // Trop tard : pas de vente. SeatReleased declenchera le remboursement dans payment.
            audit.add(booking.getUserId(), "PAYMENT_TOO_LATE", booking.getId(), "paiement recu apres expiration");
            release(booking, BookingStatus.EXPIRED);
        }
    }

    /** Paiement refuse : la place est liberee tout de suite. */
    @Transactional
    public void cancelAfterPaymentFailure(String eventId, PaymentFailed failure) {
        if (processedEvents.isNew(eventId)) {
            release(find(failure.bookingId()), BookingStatus.PAYMENT_FAILED);
        }
    }

    public List<Long> findExpiredIds() {
        return bookings.findExpiredIds(Instant.now());
    }

    @Transactional
    public void expire(Long bookingId) {
        release(find(bookingId), BookingStatus.EXPIRED);
    }

    /** Sans effet si la place n'est plus bloquee pour cette reservation : aucun risque avec plusieurs instances. */
    private void release(Booking booking, BookingStatus newStatus) {
        Long seatId = booking.getSeatId();
        if (seats.release(seatId, booking.getId()) == 0) {
            return;
        }
        changeStatus(booking.getId(), newStatus);
        audit.add(booking.getUserId(), "SEAT_RELEASED", booking.getId(), newStatus.name());
        outbox.add("SeatReleased", "seat.released", new SeatReleased(booking.getId(), booking.getShowId(), seatId,
                versionOf(seatId), newStatus.name()));
    }

    private Booking insert(Booking booking) {
        try {
            return bookings.saveAndFlush(booking);
        } catch (DataIntegrityViolationException e) {
            // Deux requetes simultanees avec la meme cle : la contrainte UNIQUE en garde une
            throw new ApiException(HttpStatus.CONFLICT, "Requete deja en cours", "Meme Idempotency-Key, reessayez");
        }
    }

    private BookingResponse replay(Booking booking, Long seatId) {
        if (!booking.getSeatId().equals(seatId)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "Idempotency-Key deja utilisee",
                    "Cette cle a servi pour une autre place");
        }
        return BookingResponse.of(booking, audit.history(booking.getId()));
    }

    private void changeStatus(Long bookingId, BookingStatus status) {
        find(bookingId).setStatus(status);
    }

    private Booking find(Long bookingId) {
        return bookings.findById(bookingId).orElseThrow(() ->
                new IllegalArgumentException("Reservation inconnue : " + bookingId));
    }

    private long versionOf(Long seatId) {
        return seats.findById(seatId).orElseThrow().getSeatVersion();
    }
}
