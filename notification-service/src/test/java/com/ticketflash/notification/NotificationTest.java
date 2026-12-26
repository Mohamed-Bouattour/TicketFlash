package com.ticketflash.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.ticketflash.notification.config.RabbitConfig;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.RabbitMQContainer;

@SpringBootTest
class NotificationTest {

    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4").withUrlParam("connectionTimeZone", "UTC");
    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4-management");

    static {
        MYSQL.start();
        RABBIT.start();
    }

    @Autowired
    RabbitTemplate rabbit;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void un_doublon_ne_previent_pas_le_client_deux_fois() {
        String duplicated = UUID.randomUUID().toString();
        send(duplicated, 1);
        send(duplicated, 1);
        send(UUID.randomUUID().toString(), 2); // traite en dernier : les deux premiers sont passes

        await().atMost(Duration.ofSeconds(10)).until(() -> count(2) == 1);
        assertThat(count(1)).isEqualTo(1);
    }

    private void send(String eventId, long bookingId) {
        String json = """
                {"eventId":"%s","type":"SeatSold","version":1,"occurredAt":"2026-01-01T10:00:00Z",
                 "payload":{"bookingId":%d,"showId":1,"seatId":1,"seatVersion":2,"userId":"alice"}}"""
                .formatted(eventId, bookingId);
        rabbit.send(RabbitConfig.EXCHANGE, "seat.sold",
                MessageBuilder.withBody(json.getBytes()).setContentType("application/json").build());
    }

    private int count(long bookingId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM notification WHERE booking_id = ?", Integer.class, bookingId);
    }
}
