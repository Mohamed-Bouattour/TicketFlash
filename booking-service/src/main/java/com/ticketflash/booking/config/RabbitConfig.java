package com.ticketflash.booking.config;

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

/** Queues ecoutees par booking-service. Chaque queue a sa dead-letter queue. */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "ticket.events";
    public static final String DEAD_LETTER_EXCHANGE = "ticket.dlx";

    public static final String SHOW_PUBLISHED = "booking.show-published";
    public static final String PAYMENT_COMPLETED = "booking.payment-completed";
    public static final String PAYMENT_FAILED = "booking.payment-failed";

    @Bean
    Jackson2JsonMessageConverter jsonConverter(ObjectMapper json) {
        return new Jackson2JsonMessageConverter(json);
    }

    @Bean
    Declarables showPublished() {
        return queueWithDlq(SHOW_PUBLISHED, "show.published");
    }

    @Bean
    Declarables paymentCompleted() {
        return queueWithDlq(PAYMENT_COMPLETED, "payment.completed");
    }

    @Bean
    Declarables paymentFailed() {
        return queueWithDlq(PAYMENT_FAILED, "payment.failed");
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
