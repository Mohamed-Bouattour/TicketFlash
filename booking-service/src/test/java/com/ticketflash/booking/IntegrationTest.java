package com.ticketflash.booking;

import com.ticketflash.booking.event.ShowPublished;
import com.ticketflash.booking.service.BookingService;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.RabbitMQContainer;

/** Base des tests : un vrai MySQL et un vrai RabbitMQ, demarres une seule fois. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
// Expiration declenchee a la main, sauf dans BookingMessagingTest
@TestPropertySource(properties = "ticketflash.expiration-delay=3600000")
public abstract class IntegrationTest {

    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withUrlParam("connectionTimeZone", "UTC");
    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4-management");

    static {
        MYSQL.start();
        RABBIT.start();
    }

    private static final AtomicLong NEXT_ID = new AtomicLong(1);

    @Autowired
    protected BookingService service;
    @Autowired
    protected JdbcTemplate jdbc;

    /** Met en vente une place neuve a 60 euros et renvoie son identifiant. */
    protected long newSeat() {
        long id = NEXT_ID.getAndIncrement();
        service.openSale(UUID.randomUUID().toString(), new ShowPublished(id, new BigDecimal("60.00"), List.of(id)));
        return id;
    }

    protected String seatStatus(long seatId) {
        return jdbc.queryForObject("SELECT status FROM seat WHERE id = ?", String.class, seatId);
    }

    protected String bookingStatus(long bookingId) {
        return jdbc.queryForObject("SELECT status FROM booking WHERE id = ?", String.class, bookingId);
    }

    /** Nombre d'evenements de ce type enregistres dans l'outbox pour cette reservation. */
    protected int events(String type, long bookingId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event
                WHERE JSON_UNQUOTE(JSON_EXTRACT(body, '$.type')) = ?
                  AND JSON_EXTRACT(body, '$.payload.bookingId') = ?""", Integer.class, type, bookingId);
    }

    protected static String key() {
        return UUID.randomUUID().toString();
    }
}
