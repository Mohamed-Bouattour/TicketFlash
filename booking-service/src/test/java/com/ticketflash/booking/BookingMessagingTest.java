package com.ticketflash.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.ticketflash.booking.config.RabbitConfig;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

/** Avec le vrai RabbitMQ : outbox, retry puis dead-letter queue, expiration automatique. */
@TestPropertySource(properties = {"ticketflash.hold-duration=2s", "ticketflash.expiration-delay=500"})
@DirtiesContext // arrete ses taches planifiees a la fin
class BookingMessagingTest extends IntegrationTest {

    @Autowired
    RabbitTemplate rabbit;
    @Autowired
    AmqpAdmin admin;

    @Test
    void outbox_garde_l_evenement_tant_qu_aucune_queue_ne_l_attend_puis_l_envoie() {
        long id = service.reserve("alice", key(), newSeat()).id();
        await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(3)).until(() -> sent(id) == 0);

        // Les consommateurs arrivent : l'evenement part, puis la place expire toute seule
        Queue queue = new Queue("test.seat");
        admin.declareQueue(queue);
        admin.declareBinding(BindingBuilder.bind(queue).to(new TopicExchange(RabbitConfig.EXCHANGE)).with("seat.*"));

        await().atMost(Duration.ofSeconds(15)).until(() -> sent(id) == 2);
        Message first = rabbit.receive("test.seat", 5000);
        assertThat(new String(first.getBody())).contains("\"type\":\"SeatReserved\"", "\"seatVersion\":1");
        assertThat(events("SeatReleased", id)).isEqualTo(1);
        assertThat(bookingStatus(id)).isEqualTo("EXPIRED");
    }

    @Test
    void message_invalide_part_en_dead_letter_queue_apres_trois_essais() {
        String json = """
                {"eventId":"%s","type":"PaymentCompleted","version":1,"occurredAt":"2026-01-01T10:00:00Z",
                 "payload":{"bookingId":987654,"amount":60.00}}""".formatted(key());
        rabbit.send(RabbitConfig.EXCHANGE, "payment.completed",
                MessageBuilder.withBody(json.getBytes()).setContentType("application/json").build());

        Message dead = rabbit.receive(RabbitConfig.PAYMENT_COMPLETED + ".dlq", 15_000);

        assertThat(dead).isNotNull();
        assertThat(new String(dead.getBody())).contains("987654");
    }

    private int sent(long bookingId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE sent_at IS NOT NULL
                AND JSON_EXTRACT(body, '$.payload.bookingId') = ?""", Integer.class, bookingId);
    }
}
