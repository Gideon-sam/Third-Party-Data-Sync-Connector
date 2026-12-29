package com.growfin.datasync.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.growfin.datasync.TestContainersConfig;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.Transform;
import com.growfin.datasync.entity.enums.TriggerType;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.service.JwtService;
import java.time.Instant;
import java.util.List;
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
class MappingControllerTest {

    private static final String GOOD_JSON = """
            {"mappings":[
              {"externalField":"id","localField":"external_id","transform":"none"},
              {"externalField":"contact.email","localField":"email","transform":"lower"}
            ]}
            """;

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private ConnectionRepository connections;
    @Autowired private FieldMappingRepository mappings;
    @Autowired private SyncRunRepository runs;

    private Long connectionId;
    private String url;

    @BeforeEach
    void startWithOneConnectionAndOneOldMapping() {
        connections.deleteAll();
        Connection connection = new Connection();
        connection.setName("Ravi Shop");
        connection.setBaseUrl("https://partner.com");
        connection.setResourcePath("/users");
        connection.setExternalKeyField("id");
        connection.setIntervalMinutes(60);
        connectionId = connections.save(connection).getId();
        mappings.save(new FieldMapping(connectionId, "email", LocalField.EMAIL, Transform.NONE));
        url = "/api/connections/" + connectionId + "/mappings";
    }

    @Test
    void getGivesTheSavedMappings() throws Exception {
        // given: the old mapping

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(200, response.getStatus());
        assertEquals("[{\"externalField\":\"email\",\"localField\":\"email\",\"transform\":\"none\"}]",
                response.getContentAsString());
    }

    @Test
    void getForUnknownConnectionGives404() throws Exception {
        // given
        String unknownUrl = "/api/connections/999999/mappings";

        // when
        MockHttpServletResponse response = send(get(unknownUrl));

        // then
        assertEquals(404, response.getStatus());
    }

    @Test
    void saveReplacesTheOldMappings() throws Exception {
        // given
        String json = GOOD_JSON;

        // when
        MockHttpServletResponse response = send(
                put(url).contentType(MediaType.APPLICATION_JSON).content(json));

        // then
        assertEquals(200, response.getStatus());
        List<FieldMapping> saved = mappings.findByConnectionIdOrderById(connectionId);
        assertEquals(2, saved.size());
        assertEquals("id", saved.get(0).getExternalField());
        assertEquals("contact.email", saved.get(1).getExternalField());
    }

    @Test
    void emptyFieldGives400WithTheRowNumber() throws Exception {
        // given
        String json = GOOD_JSON.replace("contact.email", "");

        // when
        MockHttpServletResponse response = send(
                put(url).contentType(MediaType.APPLICATION_JSON).content(json));

        // then: rows are counted from 0
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"mappings[1].externalField\":\"must not be empty\""));
    }

    @Test
    void emptyListGives400() throws Exception {
        // given
        String json = "{\"mappings\":[]}";

        // when
        MockHttpServletResponse response = send(
                put(url).contentType(MediaType.APPLICATION_JSON).content(json));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"mappings\":\"must not be empty\""));
    }

    @Test
    void unknownLocalFieldGives400() throws Exception {
        // given: we have no field called phone
        String json = GOOD_JSON.replace("\"localField\":\"email\"", "\"localField\":\"phone\"");

        // when
        MockHttpServletResponse response = send(
                put(url).contentType(MediaType.APPLICATION_JSON).content(json));

        // then
        assertEquals(400, response.getStatus());
    }

    @Test
    void brokenRuleGives400AndKeepsTheOldMapping() throws Exception {
        // given: external_id is not mapped
        String json = "{\"mappings\":[{\"externalField\":\"name\",\"localField\":\"name\",\"transform\":\"trim\"}]}";

        // when
        MockHttpServletResponse response = send(
                put(url).contentType(MediaType.APPLICATION_JSON).content(json));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("The key field id must be mapped to external_id"));
        assertEquals("email", mappings.findByConnectionIdOrderById(connectionId).get(0).getExternalField());
    }

    @Test
    void saveDuringASyncGives409() throws Exception {
        // given
        runs.save(new SyncRun(connectionId, TriggerType.MANUAL, Instant.now()));

        // when
        MockHttpServletResponse response = send(
                put(url).contentType(MediaType.APPLICATION_JSON).content(GOOD_JSON));

        // then
        assertEquals(409, response.getStatus());
        assertEquals(1, mappings.findByConnectionIdOrderById(connectionId).size());
    }

    /** Sends the request as a logged-in user. */
    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        String token = jwtService.createToken("ravi");
        return mvc.perform(request.header("Authorization", "Bearer " + token)).andReturn().getResponse();
    }
}
