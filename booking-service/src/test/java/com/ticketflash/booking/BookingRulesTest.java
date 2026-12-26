package com.ticketflash.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ticketflash.booking.dto.BookingResponse;
import com.ticketflash.booking.event.PaymentCompleted;
import com.ticketflash.booking.event.PaymentFailed;
import com.ticketflash.booking.service.ApiException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Regles metier : vente, expiration, paiement refuse ou trop tardif, doublons. */
class BookingRulesTest extends IntegrationTest {

    private static final BigDecimal PRICE = new BigDecimal("60.00");

    @Test
    void la_place_est_bloquee_dix_minutes_au_prix_connu_par_booking() {
        long seat = newSeat();
        BookingResponse booking = service.reserve("alice", key(), seat);

        assertThat(booking.amount()).isEqualByComparingTo(PRICE);
        assertThat(Duration.between(Instant.now(), booking.expiresAt())).isBetween(Duration.ofMinutes(9), Duration.ofMinutes(10));
        assertThat(service.findExpiredIds()).doesNotContain(booking.id());
        assertThat(events("SeatReserved", booking.id())).isEqualTo(1);
    }

    @Test
    void paiement_reussi_a_temps_vend_la_place() {
        long seat = newSeat();
        long id = service.reserve("alice", key(), seat).id();

        service.confirm(key(), new PaymentCompleted(id, PRICE));

        assertThat(seatStatus(seat)).isEqualTo("SOLD");
        assertThat(bookingStatus(id)).isEqualTo("CONFIRMED");
        assertThat(events("SeatSold", id)).isEqualTo(1);
    }

    @Test
    void meme_evenement_deux_fois_un_seul_effet() {
        long seat = newSeat();
        long id = service.reserve("alice", key(), seat).id();
        String eventId = key();

        service.confirm(eventId, new PaymentCompleted(id, PRICE));
        service.confirm(eventId, new PaymentCompleted(id, PRICE));

        assertThat(seatStatus(seat)).isEqualTo("SOLD");
        assertThat(events("SeatSold", id)).isEqualTo(1);
    }

    @Test
    void une_reservation_expiree_libere_la_place_une_seule_fois() {
        long seat = newSeat();
        long id = service.reserve("alice", key(), seat).id();
        makeExpired(seat, id);

        assertThat(service.findExpiredIds()).contains(id);
        service.expire(id);
        service.expire(id); // deuxieme instance du service

        assertThat(seatStatus(seat)).isEqualTo("AVAILABLE");
        assertThat(bookingStatus(id)).isEqualTo("EXPIRED");
        assertThat(events("SeatReleased", id)).isEqualTo(1);
    }

    @Test
    void paiement_trop_tardif_ne_vend_pas_et_libere_la_place() {
        long seat = newSeat();
        long id = service.reserve("alice", key(), seat).id();
        makeExpired(seat, id); // expiree, mais la tache planifiee n'est pas encore passee

        service.confirm(key(), new PaymentCompleted(id, PRICE));

        assertThat(seatStatus(seat)).isEqualTo("AVAILABLE");
        assertThat(events("SeatSold", id)).isZero();
        assertThat(events("SeatReleased", id)).isEqualTo(1);
    }

    @Test
    void paiement_tardif_ne_prend_pas_la_place_du_client_suivant() {
        long seat = newSeat();
        long alice = service.reserve("alice", key(), seat).id();
        makeExpired(seat, alice);
        service.expire(alice);
        long bob = service.reserve("bob", key(), seat).id();

        service.confirm(key(), new PaymentCompleted(alice, PRICE));

        assertThat(seatStatus(seat)).isEqualTo("HELD");
        assertThat(jdbc.queryForObject("SELECT booking_id FROM seat WHERE id = ?", Long.class, seat)).isEqualTo(bob);
    }

    @Test
    void paiement_refuse_libere_tout_de_suite() {
        long seat = newSeat();
        long id = service.reserve("alice", key(), seat).id();

        service.cancelAfterPaymentFailure(key(), new PaymentFailed(id, "refuse"));

        assertThat(seatStatus(seat)).isEqualTo("AVAILABLE");
        assertThat(bookingStatus(id)).isEqualTo("PAYMENT_FAILED");
    }

    @Test
    void meme_cle_idempotence_meme_reservation() {
        long seat = newSeat();
        String key = key();

        long first = service.reserve("alice", key, seat).id();
        long second = service.reserve("alice", key, seat).id();

        assertThat(second).isEqualTo(first);
        assertThat(events("SeatReserved", first)).isEqualTo(1);
        long other = newSeat();
        assertStatus(HttpStatus.UNPROCESSABLE_ENTITY, () -> service.reserve("alice", key, other));
    }

    @Test
    void place_inconnue_ou_reservation_d_un_autre_client() {
        long id = service.reserve("alice", key(), newSeat()).id();

        assertStatus(HttpStatus.NOT_FOUND, () -> service.reserve("alice", key(), 999_999L));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.get("bob", id));
    }

    @Test
    void la_version_augmente_et_chaque_etape_est_tracee() {
        long seat = newSeat();
        long id = service.reserve("alice", key(), seat).id();
        service.confirm(key(), new PaymentCompleted(id, PRICE));

        assertThat(jdbc.queryForObject("SELECT seat_version FROM seat WHERE id = ?", Long.class, seat)).isEqualTo(2);
        assertThat(service.get("alice", id).history()).extracting("action").containsExactly("SEAT_HELD", "SEAT_SOLD");
    }

    private void makeExpired(long seatId, long bookingId) {
        jdbc.update("UPDATE seat SET hold_expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE id = ?", seatId);
        jdbc.update("UPDATE booking SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE id = ?", bookingId);
    }

    private static void assertStatus(HttpStatus expected, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getStatus()).isEqualTo(expected));
    }
}
