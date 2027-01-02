package com.growfin.datasync.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.growfin.datasync.TestContainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.amqp.RabbitAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Starts only the RabbitMQ part of the app, with a real RabbitMQ. */
@SpringBootTest(classes = {RabbitConfig.class, JobSender.class})
// ServiceConnection... connects us to the temporary RabbitMQ, not the one on the laptop
@ImportAutoConfiguration({RabbitAutoConfiguration.class, ServiceConnectionAutoConfiguration.class})
@Import(TestContainersConfig.class)
class RabbitConfigTest {

    @Autowired private JobSender jobSender;
    @Autowired private RabbitTemplate rabbitTemplate;
    @MockitoBean private AlertMailer alertMailer; // JobSender needs one

    @Test
    void jobComesOutOfTheQueueUnchanged() {
        // given
        SyncJob job = new SyncJob(418L, 2L, 1);

        // when
        jobSender.send(RabbitConfig.MAIN_QUEUE, job);
        SyncJob received = rabbitTemplate.receiveAndConvert(
                RabbitConfig.MAIN_QUEUE, 5000, new ParameterizedTypeReference<SyncJob>() { });

        // then
        assertEquals(job, received);
    }
}
