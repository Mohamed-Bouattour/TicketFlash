package com.ticketflash.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Contrainte C2 : 100 clients demandent la meme place en meme temps, un seul l'obtient. */
class ConcurrentReservationTest extends IntegrationTest {

    @LocalServerPort
    int port;

    @Test
    void cent_reservations_simultanees_une_seule_reussit() throws Exception {
        long seatId = newSeat();
        int clients = 100;
        HttpClient http = HttpClient.newHttpClient();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(clients);
        List<Future<Integer>> answers = new ArrayList<>();
        for (int i = 0; i < clients; i++) {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/bookings"))
                    .header("Content-Type", "application/json")
                    .header("X-User-Id", "client-" + i)
                    .header("Idempotency-Key", key())
                    .POST(HttpRequest.BodyPublishers.ofString("{\"seatId\":" + seatId + "}"))
                    .build();
            answers.add(pool.submit(() -> {
                start.await(); // tout le monde part en meme temps
                return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            }));
        }
        start.countDown();

        List<Integer> codes = new ArrayList<>();
        for (Future<Integer> answer : answers) {
            codes.add(answer.get());
        }
        pool.shutdown();

        assertThat(codes).filteredOn(code -> code == 201).hasSize(1);
        assertThat(codes).filteredOn(code -> code == 409).hasSize(99);
        assertThat(seatStatus(seatId)).isEqualTo("HELD");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM booking WHERE seat_id = ?", Integer.class, seatId)).isEqualTo(1);
    }
}
