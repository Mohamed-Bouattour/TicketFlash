package com.ticketflash.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.ticketflash.payment.FakeProvider.Mode;
import com.ticketflash.payment.config.RabbitConfig;
import com.ticketflash.payment.dto.PaymentResponse;
import com.ticketflash.payment.event.SeatReleased;
import com.ticketflash.payment.event.SeatReserved;
import com.ticketflash.payment.service.ApiException;
import com.ticketflash.payment.service.PaymentService;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.RabbitMQContainer;

/** Avec un vrai MySQL, un vrai RabbitMQ et un prestataire HTTP de test. */
@SpringBootTest(properties = {"ticketflash.provider.timeout=1s", "ticketflash.retry-delay=500ms", "ticketflash.worker-delay=100"})
class PaymentTest {

    @ServiceConnection
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4").withUrlParam("connectionTimeZone", "UTC");
    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4-management");
    static final FakeProvider PROVIDER = new FakeProvider();
    static final AtomicLong NEXT_BOOKING = new AtomicLong(1);

    static {
        MYSQL.start();
        RABBIT.start();
    }

    @DynamicPropertySource
    static void providerUrl(DynamicPropertyRegistry registry) {
        registry.add("ticketflash.provider.url", PROVIDER::url);
    }

    @Autowired
    PaymentService service;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    RabbitTemplate rabbit;
    @Autowired
    CircuitBreakerRegistry breakers;

    private final long booking = NEXT_BOOKING.getAndIncrement();

    @BeforeEach
    void reset() {
        PROVIDER.mode = Mode.OK;
        PROVIDER.moneyTaken.set(0);
        breakers.circuitBreaker("provider").reset();
    }

    @Test
    void paiement_accepte() {
        reserve();
        assertThat(pay().status()).isEqualTo("PENDING"); // reponse immediate, traitement en arriere-plan

        awaitStatus("COMPLETED");
        assertThat(events("PaymentCompleted")).isEqualTo(1);
    }

    @Test
    void paiement_refuse() {
        PROVIDER.mode = Mode.DECLINE;
        reserve();
        pay();

        awaitStatus("FAILED");
        assertThat(events("PaymentFailed")).isEqualTo(1);
    }

    @Test
    void un_timeout_n_est_pas_un_echec_et_ne_debite_pas_deux_fois() {
        PROVIDER.mode = Mode.TOO_SLOW;
        reserve();
        pay();

        // Le prestataire a pris l'argent sans repondre a temps : on le retrouve en verifiant
        awaitStatus("COMPLETED");
        assertThat(PROVIDER.moneyTaken).hasValue(1);
        assertThat(events("PaymentFailed")).isZero();
        assertThat(service.get("alice", booking).history()).extracting("action").contains("PROVIDER_NO_ANSWER");
    }

    @Test
    void panne_du_prestataire_ouvre_le_circuit_puis_le_paiement_reprend() {
        PROVIDER.mode = Mode.DOWN;
        reserve();
        pay();

        CircuitBreaker breaker = breakers.circuitBreaker("provider");
        await().atMost(Duration.ofSeconds(15)).until(() -> breaker.getState() == CircuitBreaker.State.OPEN);
        int callsWhenOpened = PROVIDER.calls.get();
        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3))
                .until(() -> PROVIDER.calls.get() == callsWhenOpened); // circuit ouvert : plus aucun appel
        assertThat(status()).isEqualTo("PENDING");

        PROVIDER.mode = Mode.OK;
        awaitStatus("COMPLETED"); // le circuit se referme tout seul
    }

    @Test
    void meme_cle_un_seul_paiement_autre_cle_refusee() {
        reserve();
        service.request("alice", "cle-1", booking);
        service.request("alice", "cle-1", booking);

        awaitStatus("COMPLETED");
        assertThat(PROVIDER.moneyTaken).hasValue(1);
        assertHttp(HttpStatus.CONFLICT, () -> service.request("alice", "cle-2", booking));
    }

    @Test
    void paiement_avant_seat_reserved_ou_par_un_autre_client() {
        assertHttp(HttpStatus.CONFLICT, this::pay);
        reserve();
        assertHttp(HttpStatus.FORBIDDEN, () -> service.request("bob", id(), booking));
    }

    @Test
    void reservation_expiree_refusee() {
        service.registerReservation(id(), reserved(new BigDecimal("60.00"), Instant.now().minusSeconds(1)));
        assertHttp(HttpStatus.CONFLICT, this::pay);
    }

    @Test
    void encaisse_puis_libere_rembourse() {
        reserve();
        pay();
        awaitStatus("COMPLETED");

        release();

        awaitStatus("REFUNDED");
        assertThat(PROVIDER.charges.get("" + booking)).isEqualTo("REFUNDED");
    }

    @Test
    void libere_pendant_un_paiement_sans_reponse_rembourse_aussi() {
        PROVIDER.mode = Mode.TOO_SLOW;
        reserve();
        pay();
        await().atMost(Duration.ofSeconds(5)).until(() -> PROVIDER.charges.containsKey("" + booking));

        release();

        awaitStatus("REFUNDED");
        assertThat(events("PaymentCompleted")).isZero();
    }

    @Test
    void seat_released_recu_avant_seat_reserved() {
        release();
        reserve();

        assertThat(status()).isEqualTo("CANCELLED");
        assertHttp(HttpStatus.CONFLICT, this::pay);
    }

    @Test
    void meme_evenement_deux_fois_un_seul_effet() {
        String eventId = id();
        SeatReserved event = reserved(new BigDecimal("60.00"), Instant.now().plusSeconds(600));
        service.registerReservation(eventId, event);
        service.registerReservation(eventId, event);

        assertThat(service.get("alice", booking).history()).hasSize(1);
    }

    @Test
    void montant_negatif_part_en_dead_letter_queue_apres_trois_essais() {
        String json = """
                {"eventId":"%s","type":"SeatReserved","version":1,"occurredAt":"2026-01-01T10:00:00Z",
                 "payload":{"bookingId":%d,"showId":1,"seatId":1,"seatVersion":1,"userId":"alice",
                            "amount":-5.00,"expiresAt":"2030-01-01T10:00:00Z"}}""".formatted(id(), booking);
        long start = System.nanoTime();
        rabbit.send(RabbitConfig.EXCHANGE, "seat.reserved",
                MessageBuilder.withBody(json.getBytes()).setContentType("application/json").build());

        Message dead = rabbit.receive(RabbitConfig.SEAT_RESERVED + ".dlq", 15_000);

        assertThat(dead).isNotNull();
        // 3 essais espaces d'une seconde : au moins 2 s avant la dead-letter queue
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThan(Duration.ofMillis(1900));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM payment WHERE booking_id = ?", Integer.class, booking)).isZero();
    }

    private void reserve() {
        service.registerReservation(id(), reserved(new BigDecimal("60.00"), Instant.now().plusSeconds(600)));
    }

    private SeatReserved reserved(BigDecimal amount, Instant expiresAt) {
        return new SeatReserved(booking, 1L, 1L, 1, "alice", amount, expiresAt);
    }

    private void release() {
        service.registerRelease(id(), new SeatReleased(booking, 1L, 1L, 2, "EXPIRED"));
    }

    private PaymentResponse pay() {
        return service.request("alice", id(), booking);
    }

    private String status() {
        return jdbc.queryForObject("SELECT status FROM payment WHERE booking_id = ?", String.class, booking);
    }

    private void awaitStatus(String expected) {
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> assertThat(status()).isEqualTo(expected));
    }

    private int events(String type) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event
                WHERE JSON_UNQUOTE(JSON_EXTRACT(body, '$.type')) = ?
                  AND JSON_EXTRACT(body, '$.payload.bookingId') = ?""", Integer.class, type, booking);
    }

    private static String id() {
        return UUID.randomUUID().toString();
    }

    private static void assertHttp(HttpStatus expected, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(ApiException.class,
                e -> assertThat(e.getStatus()).isEqualTo(expected));
    }
}
