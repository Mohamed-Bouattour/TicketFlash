package com.ticketflash.catalog.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Queues ecoutees par catalog-service. Chaque queue a sa dead-letter queue. */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "ticket.events";
    public static final String DEAD_LETTER_EXCHANGE = "ticket.dlx";

    public static final String SEAT_RESERVED = "catalog.seat-reserved";
    public static final String SEAT_RELEASED = "catalog.seat-released";
    public static final String SEAT_SOLD = "catalog.seat-sold";

    @Bean
    Jackson2JsonMessageConverter jsonConverter(ObjectMapper json) {
        return new Jackson2JsonMessageConverter(json);
    }

    @Bean
    Declarables seatReserved() {
        return queueWithDlq(SEAT_RESERVED, "seat.reserved");
    }

    @Bean
    Declarables seatReleased() {
        return queueWithDlq(SEAT_RELEASED, "seat.released");
    }

    @Bean
    Declarables seatSold() {
        return queueWithDlq(SEAT_SOLD, "seat.sold");
    }

    /** Queue durable + sa .dlq : un message refuse 3 fois part dans la .dlq. */
    private static Declarables queueWithDlq(String name, String routingKey) {
        TopicExchange exchange = new TopicExchange(EXCHANGE);
        DirectExchange deadLetters = new DirectExchange(DEAD_LETTER_EXCHANGE);
        String dlqName = name + ".dlq";
        Queue queue = QueueBuilder.durable(name)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(dlqName)
                .build();
        Queue dlq = QueueBuilder.durable(dlqName).build();
        Binding toQueue = BindingBuilder.bind(queue).to(exchange).with(routingKey);
        Binding toDlq = BindingBuilder.bind(dlq).to(deadLetters).with(dlqName);
        return new Declarables(exchange, deadLetters, queue, dlq, toQueue, toDlq);
    }
}
