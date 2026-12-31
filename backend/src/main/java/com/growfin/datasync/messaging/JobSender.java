package com.growfin.datasync.messaging;

import com.growfin.datasync.entity.SyncRun;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/** Puts jobs into our queues. */
@Component
public class JobSender {

    // After sending a message, the application waits for RabbitMQ's confirmation.
    private static final long CONFIRM_TIMEOUT_MS = 5000;

    private final RabbitTemplate rabbitTemplate;

    public JobSender(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    // eg call is : jobSender.send("sync.main", run);
    public void send(String queue, SyncRun run) {
        send(queue, new SyncJob(run.getId(), run.getConnectionId(), run.getJobSeq()));
    }

    /**
     * Waits until RabbitMQ says "I have it". Throws AmqpException if it does not.
     */
    public void send(String queue, SyncJob job) {
        rabbitTemplate.invoke(rabbit -> {
            rabbit.convertAndSend(queue, job);
            rabbit.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MS);
            return null;
        });
    }
}

/*
 * send(String queue, SyncRun run);
 * send(String queue, SyncJob job);
 * METHOD OVERLOADING
 */