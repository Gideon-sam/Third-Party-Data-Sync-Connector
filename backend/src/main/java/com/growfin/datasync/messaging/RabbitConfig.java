package com.growfin.datasync.messaging;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Creates our queue in RabbitMQ. */
@Configuration
public class RabbitConfig {

    public static final String MAIN_QUEUE = "sync.main";

    /** Durable: the queue is still there after RabbitMQ restarts. */
    @Bean
    public Queue mainQueue() {
        return QueueBuilder.durable(MAIN_QUEUE).build();
    }

    /** Sends each SyncJob as JSON, so we can read it in the RabbitMQ screen. */
    @Bean
    public Jackson2JsonMessageConverter jsonConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
