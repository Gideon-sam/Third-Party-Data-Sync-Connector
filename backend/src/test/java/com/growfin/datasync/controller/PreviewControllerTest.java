package com.growfin.datasync.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.growfin.datasync.TestContainersConfig;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.Transform;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import com.growfin.datasync.service.JwtService;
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

/** Uses MockPartnerClient. Its first user is Ravi, RAVI@gmail.com, Madurai. */
@SpringBootTest(properties = "partner.allowed-hosts=partner.com")
@AutoConfigureMockMvc
@Import(TestContainersConfig.class)
class PreviewControllerTest {

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private ConnectionRepository connections;
    @Autowired private FieldMappingRepository mappings;

    private Long connectionId;
    private String url;

    @BeforeEach
    void startWithOneConnection() {
        connections.deleteAll();
        Connection connection = new Connection();
        connection.setName("Ravi Shop");
        connection.setBaseUrl("https://partner.com");
        connection.setResourcePath("/users");
        connection.setExternalKeyField("id");
        connection.setIntervalMinutes(60);
        connectionId = connections.save(connection).getId();
        url = "/api/connections/" + connectionId + "/test";
    }

    @Test
    void withoutABodyTheSavedMappingsAreUsed() throws Exception {
        // given
        mappings.save(new FieldMapping(connectionId, "email", LocalField.EMAIL, Transform.LOWER));

        // when
        MockHttpServletResponse response = send(post(url));

        // then
        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"email\":\"RAVI@gmail.com\"")); // original
        assertTrue(response.getContentAsString().contains("\"email\":\"ravi@gmail.com\"")); // mapped
    }

    @Test
    void itWorksBeforeAnyMappingExists() throws Exception {
        // given: no mappings, the admin only wants to see the partner's fields

        // when
        MockHttpServletResponse response = send(post(url));

        // then
        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"address\":{\"city\":\"Madurai\"}"));
    }

    @Test
    void mappingsInTheBodyAreUsedButNotSaved() throws Exception {
        // given
        String json = """
                {"mappings":[
                  {"externalField":"id","localField":"external_id","transform":"none"},
                  {"externalField":"address.city","localField":"city","transform":"trim"}
                ]}
                """;

        // when
        MockHttpServletResponse response = send(
                post(url).contentType(MediaType.APPLICATION_JSON).content(json));

        // then
        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"externalId\":\"1\""));
        assertEquals(0, mappings.count());
    }

    @Test
    void wrongMappingsInTheBodyGive400() throws Exception {
        // given: amount must use to_number
        String json = """
                {"mappings":[
                  {"externalField":"id","localField":"external_id","transform":"none"},
                  {"externalField":"name","localField":"amount","transform":"none"}
                ]}
                """;

        // when
        MockHttpServletResponse response = send(
                post(url).contentType(MediaType.APPLICATION_JSON).content(json));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("amount must use to_number"));
    }

    @Test
    void unknownConnectionGives404() throws Exception {
        // given
        String unknownUrl = "/api/connections/999999/test";

        // when
        MockHttpServletResponse response = send(post(unknownUrl));

        // then
        assertEquals(404, response.getStatus());
    }

    /** Sends the request as a logged-in user. */
    private MockHttpServletResponse send(MockHttpServletRequestBuilder request) throws Exception {
        String token = jwtService.createToken("ravi");
        return mvc.perform(request.header("Authorization", "Bearer " + token)).andReturn().getResponse();
    }
}
