package com.ticketflash.booking.repository;

import com.ticketflash.booking.entity.Booking;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    Optional<Booking> findByUserIdAndIdempotencyKey(String userId, String idempotencyKey);

    @Query(nativeQuery = true, value = """
            SELECT id FROM booking WHERE status = 'HELD' AND expires_at <= :now
            ORDER BY expires_at LIMIT 500""")
    List<Long> findExpiredIds(Instant now);
}
