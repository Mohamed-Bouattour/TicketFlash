package com.ticketflash.catalog.outbox;

import com.ticketflash.catalog.config.RabbitConfig;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Envoie a RabbitMQ les evenements de l'outbox.
 * Un plantage entre l'envoi et markSent provoque un second envoi : les consommateurs ignorent les doublons.
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxRepository repository;
    private final RabbitTemplate rabbit;

    public OutboxRelay(OutboxRepository repository, RabbitTemplate rabbit) {
        this.repository = repository;
        this.rabbit = rabbit;
    }

    @Scheduled(fixedDelayString = "${ticketflash.outbox-delay}")
    @Transactional
    public void sendPending() {
        for (OutboxEvent event : repository.lockPending()) {
            if (!send(event)) {
                return; // on garde l'ordre : nouvel essai au prochain passage
            }
            event.markSent(Instant.now());
        }
    }

    private boolean send(OutboxEvent event) {
        Message message = MessageBuilder.withBody(event.getBody().getBytes(StandardCharsets.UTF_8))
                .setContentType("application/json")
                .setMessageId(event.getEventId())
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
        CorrelationData confirmation = new CorrelationData(event.getEventId());
        try {
            rabbit.send(RabbitConfig.EXCHANGE, event.getRoutingKey(), message, confirmation);
            boolean accepted = confirmation.getFuture().get(5, TimeUnit.SECONDS).isAck();
            boolean noQueue = confirmation.getReturned() != null;
            if (!accepted || noQueue) {
                log.warn("Evenement {} non livre (aucune queue : {}), nouvel essai plus tard", event.getEventId(), noQueue);
                return false;
            }
            return true;
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            log.warn("RabbitMQ indisponible, evenement {} garde dans l'outbox : {}", event.getEventId(), e.toString());
            return false;
        }
    }
}
