package com.growfin.datasync.messaging;

import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Creates our queues in RabbitMQ. */
@Configuration
public class RabbitConfig {

    public static final String MAIN_QUEUE = "sync.main";
    public static final String RETRY_10S = "sync.retry.10s";
    public static final String RETRY_30S = "sync.retry.30s";
    public static final String RETRY_60S = "sync.retry.60s";
    public static final String DEAD_QUEUE = "sync.dlq";

    private static final int SEVEN_DAYS_MS = 7 * 24 * 60 * 60 * 1000;

    /** Durable: the queue is still there after RabbitMQ restarts. */
    @Bean
    public Queue mainQueue() {
        return QueueBuilder.durable(MAIN_QUEUE).build();
    }

    @Bean
    public Queue retry10sQueue() {
        return waitingQueue(RETRY_10S, 10_000);
    }

    @Bean
    public Queue retry30sQueue() {
        return waitingQueue(RETRY_30S, 30_000);
    }

    @Bean
    public Queue retry60sQueue() {
        return waitingQueue(RETRY_60S, 60_000);
    }

    /** Jobs that failed for good. Only for us to check, so they disappear after 7 days. */
    @Bean
    public Queue deadQueue() {
        return QueueBuilder.durable(DEAD_QUEUE).ttl(SEVEN_DAYS_MS).build();
    }

    /** No worker reads this queue. When the time is over, RabbitMQ moves the job to the main queue. */
    private Queue waitingQueue(String name, int waitMillis) {
        return QueueBuilder.durable(name)
                .ttl(waitMillis)
                .deadLetterExchange("")
                .deadLetterRoutingKey(MAIN_QUEUE)
                .build();
    }

    /** Sends each SyncJob as JSON, so we can read it in the RabbitMQ screen. */
    @Bean
    public Jackson2JsonMessageConverter jsonConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
