package com.ticketflash.catalog.repository;

import com.ticketflash.catalog.entity.Seat;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    Page<Seat> findByShowId(Long showId, Pageable pageable);

    @Query("SELECT s.id FROM Seat s WHERE s.showId = :showId ORDER BY s.id")
    List<Long> findIds(Long showId);

    /** N'applique que les versions plus recentes : un message en retard ne remplace pas l'etat actuel. */
    @Modifying
    @Query(nativeQuery = true, value = """
            UPDATE seat SET status = :status, seat_version = :version
            WHERE id = :seatId AND seat_version < :version""")
    int updateIfNewer(Long seatId, String status, long version);
}
