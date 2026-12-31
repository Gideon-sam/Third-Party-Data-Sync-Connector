package com.growfin.datasync.partner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.exception.InvalidConnectionException;
import com.growfin.datasync.exception.PermanentPartnerException;
import com.growfin.datasync.exception.TemporaryPartnerException;
import com.growfin.datasync.service.UrlChecker;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Calls a small partner server that runs only during the test. */
class HttpPartnerClientTest {

    private final UrlChecker urlChecker = new UrlChecker(List.of("localhost"));
    private final HttpPartnerClient client =
            new HttpPartnerClient(new PartnerRateLimiter(1), urlChecker, 100, 1);
    private final Connection connection = new Connection();

    private HttpServer partner;

    // What the partner will answer. Each test changes these
    private int status = 200;
    private String body = "[]";
    private long delayMillis = 0;
    private String retryAfter = "";
    private String calledUrl;

    @BeforeEach
    void startPartner() throws IOException {
        partner = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        partner.createContext("/", this::answer);
        partner.start();
        connection.setBaseUrl("http://localhost:" + partner.getAddress().getPort());
        connection.setResourcePath("/users");
    }

    @AfterEach
    void stopPartner() {
        partner.stop(0);
    }

    @Test
    void goodAnswerGivesTheRecords() {
        // given
        body = "[{\"id\":1,\"name\":\"Ravi\"},{\"id\":2,\"name\":\"Priya\"}]";

        // when
        List<JsonNode> records = client.fetchPage(connection, 1);

        // then
        assertEquals(2, records.size());
        assertEquals("Ravi", records.get(0).get("name").asText());
    }

    @Test
    void pageNumberAndSizeAreInTheUrl() {
        // given
        int page = 3;

        // when
        client.fetchPage(connection, page);

        // then
        assertEquals("/users?_page=3&_limit=100", calledUrl);
    }

    @Test
    void emptyListMeansNoMoreRecords() {
        // given
        body = "[]";

        // when
        List<JsonNode> records = client.fetchPage(connection, 1);

        // then
        assertTrue(records.isEmpty());
    }

    @Test
    void tooManyCallsIsTemporary() {
        // given
        status = 429;

        // when
        TemporaryPartnerException error = assertThrows(
                TemporaryPartnerException.class, () -> client.fetchPage(connection, 1));

        // then
        assertEquals("The partner replied with 429", error.getMessage());
    }

    @Test
    void retryAfterIsRead() {
        // given
        status = 429;
        retryAfter = "45";

        // when
        TemporaryPartnerException error = assertThrows(
                TemporaryPartnerException.class, () -> client.fetchPage(connection, 1));

        // then
        assertEquals(45, error.getWaitSeconds());
    }

    @Test
    void serverErrorIsTemporary() {
        // given
        status = 500;

        // when, then
        assertThrows(TemporaryPartnerException.class, () -> client.fetchPage(connection, 1));
    }

    @Test
    void slowPartnerIsTemporary() {
        // given: we wait at most 1 second
        delayMillis = 1500;

        // when, then
        assertThrows(TemporaryPartnerException.class, () -> client.fetchPage(connection, 1));
    }

    @Test
    void partnerThatIsOffIsTemporary() {
        // given
        partner.stop(0);

        // when, then
        assertThrows(TemporaryPartnerException.class, () -> client.fetchPage(connection, 1));
    }

    @Test
    void notFoundIsPermanent() {
        // given
        status = 404;

        // when
        PermanentPartnerException error = assertThrows(
                PermanentPartnerException.class, () -> client.fetchPage(connection, 1));

        // then
        assertEquals("The partner replied with 404", error.getMessage());
    }

    @Test
    void redirectIsNotFollowed() {
        // given: 302 = "go to another address"
        status = 302;

        // when, then
        assertThrows(PermanentPartnerException.class, () -> client.fetchPage(connection, 1));
    }

    @Test
    void answerThatIsNotAListIsPermanent() {
        // given
        body = "{\"id\":1}";

        // when
        PermanentPartnerException error = assertThrows(
                PermanentPartnerException.class, () -> client.fetchPage(connection, 1));

        // then
        assertEquals("The partner's answer is not a list", error.getMessage());
    }

    @Test
    void answerThatIsNotJsonIsPermanent() {
        // given
        body = "<html>hello</html>";

        // when
        PermanentPartnerException error = assertThrows(
                PermanentPartnerException.class, () -> client.fetchPage(connection, 1));

        // then
        assertEquals("The partner's answer is not valid JSON", error.getMessage());
    }

    @Test
    void hostThatIsNotAllowedIsNeverCalled() {
        // given
        connection.setBaseUrl("https://evil.com");

        // when, then
        assertThrows(InvalidConnectionException.class, () -> client.fetchPage(connection, 1));
    }

    private void answer(HttpExchange exchange) throws IOException {
        calledUrl = exchange.getRequestURI().toString();
        sleep(delayMillis);
        exchange.getResponseHeaders().add("Retry-After", retryAfter);
        if (status == 302) {
            exchange.getResponseHeaders().add("Location", connection.getBaseUrl() + "/other");
            status = 200; // following it would give a good answer
            exchange.sendResponseHeaders(302, -1);
        } else {
            exchange.sendResponseHeaders(status, body.length());
            exchange.getResponseBody().write(body.getBytes());
        }
        exchange.close();
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
