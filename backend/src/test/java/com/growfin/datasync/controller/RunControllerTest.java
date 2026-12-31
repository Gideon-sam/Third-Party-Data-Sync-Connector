package com.growfin.datasync.controller;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.growfin.datasync.TestContainersConfig;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.SyncError;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.Transform;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import com.growfin.datasync.repository.SyncErrorRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.service.JwtService;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Tests the whole path: controller, service, repository and a real MySQL. */
@SpringBootTest(properties = "partner.allowed-hosts=partner.com")
@AutoConfigureMockMvc
@Import(TestContainersConfig.class)
class RunControllerTest {

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private ConnectionRepository connections;
    @Autowired private FieldMappingRepository mappings;
    @Autowired private SyncRunRepository runs;
    @Autowired private SyncErrorRepository errors;

    private Long connectionId;

    @BeforeEach
    void startWithOneConnection() {
        connections.deleteAll();
        connectionId = saveConnection("Ravi Shop");
    }

    @Test
    void syncNowGives202AndTheSyncRuns() throws Exception {
        // given
        mappings.save(new FieldMapping(connectionId, "id", LocalField.EXTERNAL_ID, Transform.NONE));

        // when
        MockHttpServletResponse response = send(post("/api/connections/" + connectionId + "/sync"));

        // then
        SyncRun run = runs.findAll().get(0);
        assertEquals(202, response.getStatus());
        assertEquals("{\"runId\":" + run.getId() + ",\"status\":\"RUNNING\"}", response.getContentAsString());
        await().atMost(Duration.ofSeconds(20)).until(() -> isDone(run.getId()));
    }

    @Test
    void syncNowWhileOneIsRunningGives409() throws Exception {
        // given
        mappings.save(new FieldMapping(connectionId, "id", LocalField.EXTERNAL_ID, Transform.NONE));
        saveRunningRun(connectionId, TriggerType.MANUAL, "2026-12-30T10:00:00Z");

        // when
        MockHttpServletResponse response = send(post("/api/connections/" + connectionId + "/sync"));

        // then
        assertEquals(409, response.getStatus());
    }

    @Test
    void syncNowWithoutMappingsGives400() throws Exception {
        // given
        String url = "/api/connections/" + connectionId + "/sync";

        // when
        MockHttpServletResponse response = send(post(url));

        // then
        assertEquals(400, response.getStatus());
        assertEquals(0, runs.count());
    }

    @Test
    void syncNowForUnknownConnectionGives404() throws Exception {
        // given
        String url = "/api/connections/999999/sync";

        // when
        MockHttpServletResponse response = send(post(url));

        // then
        assertEquals(404, response.getStatus());
    }

    @Test
    void syncNowWithoutTokenGives401() throws Exception {
        // given
        String url = "/api/connections/" + connectionId + "/sync";

        // when
        MockHttpServletResponse response = mvc.perform(post(url)).andReturn().getResponse();

        // then
        assertEquals(401, response.getStatus());
    }

    @Test
    void tryAgainGives202AndANewRun() throws Exception {
        // given
        mappings.save(new FieldMapping(connectionId, "id", LocalField.EXTERNAL_ID, Transform.NONE));
        Long failedRun = saveFailedRun("The partner replied with 404");

        // when
        MockHttpServletResponse response = send(post("/api/runs/" + failedRun + "/retry"));

        // then
        Long newRun = runs.findFirstByConnectionIdOrderByStartedAtDesc(connectionId).orElseThrow().getId();
        assertEquals(202, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"runId\":" + newRun));
        assertEquals(RunStatus.FAILED, runs.findById(failedRun).orElseThrow().getStatus());
        await().atMost(Duration.ofSeconds(20)).until(() -> isDone(newRun));
    }

    @Test
    void tryAgainForARunningRunGives409() throws Exception {
        // given
        Long runningRun = saveRunningRun(connectionId, TriggerType.MANUAL, "2026-12-30T10:00:00Z");

        // when
        MockHttpServletResponse response = send(post("/api/runs/" + runningRun + "/retry"));

        // then
        assertEquals(409, response.getStatus());
    }

    @Test
    void tryAgainForUnknownRunGives404() throws Exception {
        // given
        String url = "/api/runs/999999/retry";

        // when
        MockHttpServletResponse response = send(post(url));

        // then
        assertEquals(404, response.getStatus());
    }

    @Test
    void listGivesTheNewestRunFirst() throws Exception {
        // given
        Long oldRun = saveRunningRun(connectionId, TriggerType.MANUAL, "2026-12-29T10:00:00Z");
        Long newRun = saveRunningRun(connectionId, TriggerType.MANUAL, "2026-12-30T10:00:00Z");

        // when
        String json = send(get("/api/runs")).getContentAsString();

        // then
        assertTrue(json.indexOf("\"id\":" + newRun) < json.indexOf("\"id\":" + oldRun));
        assertEquals(2, countRuns(json));
    }

    @Test
    void connectionFilterHidesOtherConnections() throws Exception {
        // given
        Long otherConnection = saveConnection("Sam Shop");
        Long run = saveRunningRun(connectionId, TriggerType.MANUAL, "2026-12-30T10:00:00Z");
        saveRunningRun(otherConnection, TriggerType.MANUAL, "2026-12-30T10:00:00Z");

        // when
        String json = send(get("/api/runs?connectionId=" + connectionId)).getContentAsString();

        // then
        assertEquals(1, countRuns(json));
        assertTrue(json.contains("\"id\":" + run));
    }

    @Test
    void statusFilterWorks() throws Exception {
        // given
        saveRunningRun(connectionId, TriggerType.MANUAL, "2026-12-30T10:00:00Z");
        Long failedRun = saveFailedRun("The partner replied with 404");

        // when
        String json = send(get("/api/runs?status=FAILED")).getContentAsString();

        // then
        assertEquals(1, countRuns(json));
        assertTrue(json.contains("\"id\":" + failedRun));
    }

    @Test
    void triggerFilterWorks() throws Exception {
        // given
        saveRunningRun(connectionId, TriggerType.MANUAL, "2026-12-30T10:00:00Z");
        Long timerRun = saveRunningRun(connectionId, TriggerType.SCHEDULED, "2026-12-30T11:00:00Z");

        // when
        String json = send(get("/api/runs?trigger=SCHEDULED")).getContentAsString();

        // then
        assertEquals(1, countRuns(json));
        assertTrue(json.contains("\"id\":" + timerRun));
    }

    @Test
    void dateFilterIncludesTheWholeLastDay() throws Exception {
        // given
        saveRunningRun(connectionId, TriggerType.MANUAL, "2026-12-28T23:59:59Z"); // the day before
        saveRunningRun(connectionId, TriggerType.MANUAL, "2026-12-29T00:00:00Z"); // first moment
        saveRunningRun(connectionId, TriggerType.MANUAL, "2026-12-29T23:59:59Z"); // last second
        saveRunningRun(connectionId, TriggerType.MANUAL, "2026-12-30T00:00:00Z"); // the day after

        // when
        String json = send(get("/api/runs?from=2026-12-29&to=2026-12-29")).getContentAsString();

        // then
        assertEquals(2, countRuns(json));
    }

    @Test
    void wrongFilterGives400() throws Exception {
        // given
        String url = "/api/runs?status=abc";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"status\":\"is not valid\""));
    }

    @Test
    void wrongDateGives400() throws Exception {
        // given
        String url = "/api/runs?from=30-12-2026";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(400, response.getStatus());
    }

    @Test
    void pageOf500RunsGives400() throws Exception {
        // given
        String url = "/api/runs?size=500";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(400, response.getStatus());
    }

    @Test
    void getGivesTheRunWithItsReason() throws Exception {
        // given
        Long runId = saveFailedRun("The partner replied with 404");

        // when
        MockHttpServletResponse response = send(get("/api/runs/" + runId));

        // then
        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"status\":\"FAILED\""));
        assertTrue(response.getContentAsString().contains("\"lastError\":\"The partner replied with 404\""));
    }

    @Test
    void getGivesTheLastPageAndTheRetryNumber() throws Exception {
        // given
        SyncRun run = new SyncRun(connectionId, TriggerType.MANUAL, Instant.parse("2026-12-30T10:00:00Z"));
        run.pageSaved(5, 100, 0, 0, 0, Instant.parse("2026-12-30T10:01:00Z"));
        run.countFailure(Instant.parse("2026-12-30T10:02:00Z"));
        Long runId = runs.save(run).getId();

        // when
        String json = send(get("/api/runs/" + runId)).getContentAsString();

        // then
        assertTrue(json.contains("\"lastPage\":5"));
        assertTrue(json.contains("\"attempt\":1"));
    }

    @Test
    void getUnknownRunGives404() throws Exception {
        // given
        String url = "/api/runs/999999";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(404, response.getStatus());
    }

    @Test
    void errorsGiveTheBadRecords() throws Exception {
        // given
        Long runId = saveRunningRun(connectionId, TriggerType.MANUAL, "2026-12-30T10:00:00Z");
        errors.save(new SyncError(runId, "8", "amount is not a number"));

        // when
        MockHttpServletResponse response = send(get("/api/runs/" + runId + "/errors"));

        // then
        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString()
                .contains("{\"externalId\":\"8\",\"message\":\"amount is not a number\"}"));
    }

    @Test
    void errorsOfUnknownRunGive404() throws Exception {
        // given
        String url = "/api/runs/999999/errors";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(404, response.getStatus());
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        String token = jwtService.createToken("ravi");
        return mvc.perform(request.header("Authorization", "Bearer " + token)).andReturn().getResponse();
    }

    private Long saveConnection(String name) {
        Connection connection = new Connection();
        connection.setName(name);
        connection.setBaseUrl("https://partner.com");
        connection.setResourcePath("/users");
        connection.setExternalKeyField("id");
        connection.setIntervalMinutes(60);
        return connections.save(connection).getId();
    }

    private Long saveRunningRun(Long connection, TriggerType trigger, String startedAt) {
        return runs.save(new SyncRun(connection, trigger, Instant.parse(startedAt))).getId();
    }

    private Long saveFailedRun(String reason) {
        SyncRun run = new SyncRun(connectionId, TriggerType.MANUAL, Instant.parse("2026-12-30T09:00:00Z"));
        run.markFailed(reason, Instant.parse("2026-12-30T09:01:00Z"));
        return runs.save(run).getId();
    }

    private boolean isDone(Long runId) {
        return runs.findById(runId).orElseThrow().getStatus() == RunStatus.DONE;
    }

    /** Every run in the JSON has exactly one "fetched". */
    private static int countRuns(String json) {
        return json.split("\"fetched\"").length - 1;
    }
}
