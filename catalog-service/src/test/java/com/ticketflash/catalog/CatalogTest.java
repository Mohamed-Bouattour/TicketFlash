package com.ticketflash.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.ticketflash.catalog.config.RabbitConfig;
import com.ticketflash.catalog.dto.ShowRequest;
import com.ticketflash.catalog.entity.SeatStatus;
import com.ticketflash.catalog.service.CatalogService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.RabbitMQContainer;

/** Avec un vrai MySQL et un vrai RabbitMQ. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CatalogTest {

    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4").withUrlParam("connectionTimeZone", "UTC");
    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4-management");

    static {
        MYSQL.start();
        RABBIT.start();
    }

    @Autowired
    CatalogService service;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TestRestTemplate http;
    @Autowired
    RabbitTemplate rabbit;

    @Test
    void creer_un_spectacle_cree_ses_places_et_un_evenement_dans_l_outbox() {
        long show = newShow(2, 3);

        assertThat(jdbc.queryForList("SELECT label FROM seat WHERE show_id = ? ORDER BY id", String.class, show))
                .containsExactly("A1", "A2", "A3", "B1", "B2", "B3");
        String body = jdbc.queryForObject("""
                SELECT body FROM outbox_event WHERE JSON_EXTRACT(body, '$.payload.showId') = ?""", String.class, show);
        assertThat(body).contains("\"type\":\"ShowPublished\"", "\"price\":60.00");
    }

    @Test
    void les_listes_sont_paginees() {
        long show = newShow(2, 3);

        ResponseEntity<String> page = http.getForEntity("/api/shows/" + show + "/seats?size=4", String.class);

        assertThat(page.getStatusCode().value()).isEqualTo(200);
        assertThat(page.getBody()).contains("\"totalElements\":6", "\"totalPages\":2");
    }

    @Test
    void les_erreurs_sont_au_format_problem_detail() {
        ResponseEntity<String> answer = http.getForEntity("/api/shows/999999/seats", String.class);

        assertThat(answer.getStatusCode().value()).isEqualTo(404);
        assertThat(answer.getHeaders().getContentType()).hasToString("application/problem+json");
    }

    @Test
    void un_message_en_retard_est_ignore() {
        long seat = newSeat();

        service.updateSeat(id(), seat, SeatStatus.SOLD, 2);
        service.updateSeat(id(), seat, SeatStatus.HELD, 1); // arrive apres, mais plus ancien

        assertThat(status(seat)).isEqualTo("SOLD");
    }

    @Test
    void seat_sold_recu_par_rabbitmq_met_a_jour_l_affichage() {
        long seat = newSeat();

        send("seat.sold", "SeatSold", seat, 2);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> assertThat(status(seat)).isEqualTo("SOLD"));
    }

    @Test
    void message_illisible_part_en_dead_letter_queue() {
        rabbit.send(RabbitConfig.EXCHANGE, "seat.released",
                MessageBuilder.withBody("pas du json".getBytes()).setContentType("application/json").build());

        Message dead = rabbit.receive(RabbitConfig.SEAT_RELEASED + ".dlq", 15_000);

        assertThat(dead).isNotNull();
    }

    private void send(String routingKey, String type, long seatId, long version) {
        String json = """
                {"eventId":"%s","type":"%s","version":1,"occurredAt":"2026-01-01T10:00:00Z",
                 "payload":{"bookingId":1,"showId":1,"seatId":%d,"seatVersion":%d,"userId":"alice"}}"""
                .formatted(id(), type, seatId, version);
        rabbit.send(RabbitConfig.EXCHANGE, routingKey,
                MessageBuilder.withBody(json.getBytes()).setContentType("application/json").build());
    }

    private long newShow(int rows, int seatsPerRow) {
        return service.create(new ShowRequest("Concert", "Stade", Instant.now().plus(Duration.ofDays(30)),
                new BigDecimal("60.00"), rows, seatsPerRow)).id();
    }

    private long newSeat() {
        return jdbc.queryForObject("SELECT MIN(id) FROM seat WHERE show_id = ?", Long.class, newShow(1, 1));
    }

    private String status(long seatId) {
        return jdbc.queryForObject("SELECT status FROM seat WHERE id = ?", String.class, seatId);
    }

    private static String id() {
        return UUID.randomUUID().toString();
    }
}
