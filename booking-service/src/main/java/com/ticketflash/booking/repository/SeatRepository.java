package com.ticketflash.booking.repository;

import com.ticketflash.booking.entity.Seat;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/**
 * Changements d'etat d'une place : un seul UPDATE conditionnel a chaque fois.
 * MySQL verrouille la ligne, donc un seul client peut gagner. Resultat : 1 = reussi, 0 = trop tard.
 */
public interface SeatRepository extends JpaRepository<Seat, Long> {

    /** AVAILABLE -> HELD : c'est ici que la survente est impossible. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE seat SET status = 'HELD', booking_id = :bookingId, hold_expires_at = :expiresAt,
                            seat_version = seat_version + 1
            WHERE id = :seatId AND status = 'AVAILABLE'""")
    int hold(Long seatId, Long bookingId, Instant expiresAt);

    /** HELD -> SOLD : seulement pour cette reservation, et avant l'expiration. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE seat SET status = 'SOLD', seat_version = seat_version + 1
            WHERE id = :seatId AND booking_id = :bookingId AND status = 'HELD' AND hold_expires_at > :now""")
    int sell(Long seatId, Long bookingId, Instant now);

    /** HELD -> AVAILABLE : sans effet si la place est vendue ou reprise par un autre client. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE seat SET status = 'AVAILABLE', booking_id = NULL, hold_expires_at = NULL,
                            seat_version = seat_version + 1
            WHERE id = :seatId AND booking_id = :bookingId AND status = 'HELD'""")
    int release(Long seatId, Long bookingId);
}
