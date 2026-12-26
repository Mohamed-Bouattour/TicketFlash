package com.ticketflash.catalog.controller;

import com.ticketflash.catalog.dto.PageResponse;
import com.ticketflash.catalog.dto.SeatResponse;
import com.ticketflash.catalog.dto.ShowRequest;
import com.ticketflash.catalog.dto.ShowResponse;
import com.ticketflash.catalog.service.CatalogService;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Duration;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Catalogue public. La gateway reserve la creation au role ORGANIZER. */
@RestController
@RequestMapping("/api/shows")
public class ShowController {

    private final CatalogService service;

    public ShowController(CatalogService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ShowResponse> create(@Valid @RequestBody ShowRequest request) {
        ShowResponse show = service.create(request);
        return ResponseEntity.created(URI.create("/api/shows/" + show.id() + "/seats")).body(show);
    }

    @GetMapping
    public ResponseEntity<PageResponse<ShowResponse>> list(
            @ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return cacheable(service.listShows(pageable));
    }

    @GetMapping("/{id}/seats")
    public ResponseEntity<PageResponse<SeatResponse>> seats(@PathVariable Long id,
            @ParameterObject @PageableDefault(size = 100, sort = "id") Pageable pageable) {
        return cacheable(service.listSeats(id, pageable));
    }

    /** Un navigateur ou un CDN peut garder la reponse 1 seconde : utile pendant le pic. */
    private static <T> ResponseEntity<T> cacheable(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofSeconds(1)).cachePublic()).body(body);
    }
}
