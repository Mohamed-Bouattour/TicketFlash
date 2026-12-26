package com.ticketflash.catalog.service;

import com.ticketflash.catalog.dto.PageResponse;
import com.ticketflash.catalog.dto.SeatResponse;
import com.ticketflash.catalog.dto.ShowRequest;
import com.ticketflash.catalog.dto.ShowResponse;
import com.ticketflash.catalog.entity.SeatStatus;
import com.ticketflash.catalog.entity.ShowEvent;
import com.ticketflash.catalog.event.ShowPublished;
import com.ticketflash.catalog.outbox.Outbox;
import com.ticketflash.catalog.repository.ProcessedEventRepository;
import com.ticketflash.catalog.repository.SeatBatchRepository;
import com.ticketflash.catalog.repository.SeatRepository;
import com.ticketflash.catalog.repository.ShowRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CatalogService {

    private final ShowRepository shows;
    private final SeatRepository seats;
    private final SeatBatchRepository seatBatch;
    private final ProcessedEventRepository processedEvents;
    private final Outbox outbox;

    public CatalogService(ShowRepository shows, SeatRepository seats, SeatBatchRepository seatBatch,
                          ProcessedEventRepository processedEvents, Outbox outbox) {
        this.shows = shows;
        this.seats = seats;
        this.seatBatch = seatBatch;
        this.processedEvents = processedEvents;
        this.outbox = outbox;
    }

    /** Cree le spectacle et ses places, puis previent booking (via l'outbox). */
    @Transactional
    public ShowResponse create(ShowRequest request) {
        ShowEvent show = shows.save(new ShowEvent(request.title(), request.venue(), request.startsAt(), request.price()));
        seatBatch.insertAvailable(show.getId(), labels(request.rows(), request.seatsPerRow()));
        outbox.add("ShowPublished", "show.published",
                new ShowPublished(show.getId(), show.getPrice(), seats.findIds(show.getId())));
        return ShowResponse.of(show);
    }

    @Transactional(readOnly = true)
    public PageResponse<ShowResponse> listShows(Pageable pageable) {
        return PageResponse.of(shows.findAll(pageable).map(ShowResponse::of));
    }

    @Transactional(readOnly = true)
    public PageResponse<SeatResponse> listSeats(Long showId, Pageable pageable) {
        if (!shows.existsById(showId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Spectacle introuvable", "Spectacle " + showId + " inconnu");
        }
        return PageResponse.of(seats.findByShowId(showId, pageable).map(SeatResponse::of));
    }

    /** Copie l'etat envoye par booking, sauf si le message est un doublon ou s'il arrive en retard. */
    @Transactional
    public void updateSeat(String eventId, Long seatId, SeatStatus status, long version) {
        if (processedEvents.isNew(eventId)) {
            seats.updateIfNewer(seatId, status.name(), version);
        }
    }

    private static List<String> labels(int rows, int seatsPerRow) {
        List<String> labels = new ArrayList<>();
        for (int row = 0; row < rows; row++) {
            for (int number = 1; number <= seatsPerRow; number++) {
                labels.add((char) ('A' + row) + "" + number);
            }
        }
        return labels;
    }
}
