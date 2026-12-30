package com.growfin.datasync.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.growfin.datasync.TestContainersConfig;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.service.JwtService;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Tests the whole path: controller, service, repository and a real MySQL. */
@SpringBootTest(properties = "partner.allowed-hosts=partner.com")
@AutoConfigureMockMvc
@Import(TestContainersConfig.class)
class ConnectionControllerTest {

    private static final String GOOD_JSON = """
            {"name":"Ravi Shop","baseUrl":"https://partner.com","resourcePath":"/users",
             "externalKeyField":"id","intervalMinutes":60,"active":true}
            """;

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private ConnectionRepository connections;
    @Autowired private SyncRunRepository runs;

    @BeforeEach
    void startWithNoConnections() {
        connections.deleteAll();
    }

    @Test
    void createGives201AndSaves() throws Exception {
        // given
        String json = GOOD_JSON;

        // when
        MockHttpServletResponse response = send(
                post("/api/connections").contentType(MediaType.APPLICATION_JSON).content(json));

        // then
        assertEquals(201, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"name\":\"Ravi Shop\""));
        assertEquals(1, connections.count());
    }

    @Test
    void emptyNameGives400AndSavesNothing() throws Exception {
        // given
        String json = GOOD_JSON.replace("Ravi Shop", "");

        // when
        MockHttpServletResponse response = send(
                post("/api/connections").contentType(MediaType.APPLICATION_JSON).content(json));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"name\":\"must not be empty\""));
        assertEquals(0, connections.count());
    }

    @Test
    void intervalOf4MinutesGives400() throws Exception {
        // given
        String json = GOOD_JSON.replace("60", "4");

        // when
        MockHttpServletResponse response = send(
                post("/api/connections").contentType(MediaType.APPLICATION_JSON).content(json));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"intervalMinutes\":\"must be at least 5\""));
    }

    @Test
    void hostNotAllowedGives400() throws Exception {
        // given
        String json = GOOD_JSON.replace("partner.com", "evil.com");

        // when
        MockHttpServletResponse response = send(
                post("/api/connections").contentType(MediaType.APPLICATION_JSON).content(json));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"baseUrl\":\"this host is not allowed\""));
    }

    @Test
    void getGivesTheConnection() throws Exception {
        // given
        Long id = saveConnection("Ravi Shop");

        // when
        MockHttpServletResponse response = send(get("/api/connections/" + id));

        // then
        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"name\":\"Ravi Shop\""));
    }

    @Test
    void listShowsTheLastRun() throws Exception {
        // given: an old run and a new one
        Long id = saveConnection("Ravi Shop");
        runs.save(new SyncRun(id, TriggerType.MANUAL, Instant.parse("2026-12-29T10:00:00Z")));
        Long newRun = runs.save(
                new SyncRun(id, TriggerType.MANUAL, Instant.parse("2026-12-30T10:00:00Z"))).getId();

        // when
        MockHttpServletResponse response = send(get("/api/connections"));

        // then
        assertTrue(response.getContentAsString().contains("\"lastRun\":{\"id\":" + newRun));
    }

    @Test
    void getUnknownConnectionGives404() throws Exception {
        // given
        String url = "/api/connections/999999";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(404, response.getStatus());
        assertTrue(response.getContentAsString().contains("Connection 999999 not found"));
    }

    @Test
    void listGivesTheNewestFirstInPages() throws Exception {
        // given
        saveConnection("Old Shop");
        saveConnection("New Shop");

        // when: the first page, 1 connection per page
        MockHttpServletResponse response = send(get("/api/connections?page=0&size=1"));

        // then
        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("New Shop"));
        assertFalse(response.getContentAsString().contains("Old Shop"));
        assertTrue(response.getContentAsString().contains("\"totalElements\":2"));
    }

    @Test
    void moreThan100PerPageGives400() throws Exception {
        // given
        String url = "/api/connections?size=101";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"size\":\"must be at most 100\""));
    }

    @Test
    void updateChangesTheConnection() throws Exception {
        // given
        Long id = saveConnection("Old Shop");

        // when
        MockHttpServletResponse response = send(
                put("/api/connections/" + id).contentType(MediaType.APPLICATION_JSON).content(GOOD_JSON));

        // then
        assertEquals(200, response.getStatus());
        assertEquals("Ravi Shop", connections.findById(id).orElseThrow().getName());
    }

    @Test
    void deleteGives204AndRemovesIt() throws Exception {
        // given
        Long id = saveConnection("Ravi Shop");

        // when
        MockHttpServletResponse response = send(delete("/api/connections/" + id));

        // then
        assertEquals(204, response.getStatus());
        assertFalse(connections.existsById(id));
    }

    @Test
    void deleteDuringASyncGives409() throws Exception {
        // given
        Long id = saveConnection("Ravi Shop");
        runs.save(new SyncRun(id, TriggerType.MANUAL, Instant.now()));

        // when
        MockHttpServletResponse response = send(delete("/api/connections/" + id));

        // then
        assertEquals(409, response.getStatus());
        assertTrue(connections.existsById(id));
    }

    /** Sends the request as a logged-in user. */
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
        connection.setActive(true);
        return connections.save(connection).getId();
    }
}
