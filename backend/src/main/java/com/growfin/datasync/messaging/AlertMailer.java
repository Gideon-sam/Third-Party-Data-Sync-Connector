package com.growfin.datasync.messaging;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/** Sends a Gmail when RabbitMQ does not answer. Without the MAIL_ settings, it does nothing. */
@Component
public class AlertMailer {

    private static final Logger log = LoggerFactory.getLogger(AlertMailer.class);
    private static final Duration GAP = Duration.ofMinutes(30);
    // A person in India reads this mail. In the database, all times stay UTC
    private static final DateTimeFormatter TIME = DateTimeFormatter
            .ofPattern("d MMM yyyy, h:mm a 'IST'", Locale.ENGLISH)
            .withZone(ZoneId.of("Asia/Kolkata"));

    private static final String FROM_NAME = "Growfin Data Sync Connector";

    // cid:banner = the picture that we attach below. %% = one normal % sign
    private static final String HTML = """
            <div style="max-width:600px; margin:auto; border:1px solid #dee2e6; background:white; font-family:Arial,sans-serif; color:#333333">
              <img src="cid:banner" alt="Growfin" width="600" style="display:block; width:100%%">
              <div style="padding:24px; border-top:4px solid #4f4dd3">
                <h2 style="margin-top:0; color:#4f4dd3">RabbitMQ is not answering</h2>
                <p>The Data Sync app could not send a job to RabbitMQ.</p>
                <p>
                  Connection ID: <b>%d</b><br>
                  Sync number: <b>%d</b><br>
                  Time: <b>%s</b>
                </p>
                <p><b>No data is lost.</b> The app sends the job again by itself when RabbitMQ is back.</p>
                <p><b>What to do</b></p>
                <ol>
                  <li>Check that RabbitMQ is running.</li>
                  <li>If it is not, start it: <code>docker compose start rabbitmq</code></li>
                </ol>
                <p style="font-size:12px; color:#868e96">Growfin Data Sync Connector</p>
              </div>
            </div>
            """;

    private final JavaMailSender mailSender;
    private final String from;
    private final String to;
    private Instant lastMailAt = Instant.EPOCH; // never

    public AlertMailer(
            JavaMailSender mailSender,
            @Value("${spring.mail.username}") String from,
            @Value("${alert.mail-to}") String to) {
        this.mailSender = mailSender;
        this.from = from;
        this.to = to;
    }

    /** Async: runs in the background, so "Sync now" does not wait for Gmail. */
    @Async
    public synchronized void rabbitIsDown(SyncJob job) {
        boolean sentRecently = lastMailAt.plus(GAP).isAfter(Instant.now());
        if (to.isBlank() || sentRecently) {
            return;
        }
        try {
            MimeMessage mail = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mail, true, "UTF-8"); // true = with a picture
            helper.setFrom(from, FROM_NAME);
            helper.setTo(to);
            helper.setSubject("[Data Sync] RabbitMQ is not answering");
            helper.setText(HTML.formatted(job.connectionId(), job.runId(), TIME.format(Instant.now())), true); // true = HTML
            helper.addInline("banner", new ClassPathResource("mail/growfin-banner.png"));
            mailSender.send(mail);
            lastMailAt = Instant.now();
            log.info("Sent the alert mail: RabbitMQ is not answering");
        } catch (MailException | MessagingException | UnsupportedEncodingException e) {
            // A mail problem must never break a sync
            log.error("Could not send the alert mail", e);
        }
    }
}
