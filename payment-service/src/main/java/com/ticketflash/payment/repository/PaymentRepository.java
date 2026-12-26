package com.ticketflash.payment.repository;

import com.ticketflash.payment.entity.Payment;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByBookingId(Long bookingId);

    /** Verrouille la ligne : deux changements sur le meme paiement passent l'un apres l'autre. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.bookingId = :bookingId")
    Optional<Payment> lockByBookingId(Long bookingId);

    /** Cree la ligne si besoin. SeatReserved et SeatReleased peuvent arriver dans n'importe quel ordre. */
    @Modifying
    @Query(nativeQuery = true, value = "INSERT IGNORE INTO payment (booking_id, status) VALUES (:bookingId, 'EXPECTED')")
    void createIfAbsent(Long bookingId);

    @Query(nativeQuery = true, value = """
            SELECT booking_id FROM payment
            WHERE status IN ('PENDING', 'REFUND_PENDING') AND next_attempt_at <= :now
            ORDER BY next_attempt_at LIMIT :max""")
    List<Long> findDue(Instant now, int max);

    /**
     * Reserve le travail jusqu'a :until. Resultat 1 : cette instance s'en occupe.
     * Si elle plante, une autre le reprendra apres ce delai.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE payment SET next_attempt_at = :until, attempts = attempts + 1
            WHERE booking_id = :bookingId AND status IN ('PENDING', 'REFUND_PENDING') AND next_attempt_at <= :now""")
    int claim(Long bookingId, Instant now, Instant until);
}
