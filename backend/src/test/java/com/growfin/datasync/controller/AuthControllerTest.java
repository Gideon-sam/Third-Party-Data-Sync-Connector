package com.growfin.datasync.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.growfin.datasync.TestContainersConfig;
import com.growfin.datasync.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

/** The test admin is ravi, with the password secret123 (see config/application.properties). */
@SpringBootTest(properties = "partner.allowed-hosts=partner.com")
@AutoConfigureMockMvc
@Import(TestContainersConfig.class)
class AuthControllerTest {

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;

    @Test
    void goodLoginGivesAToken() throws Exception {
        // given
        String json = "{\"username\":\"ravi\",\"password\":\"secret123\"}";

        // when
        MockHttpServletResponse response = login(json);

        // then: the reply is {"token":"..."}
        assertEquals(200, response.getStatus());
        String token = response.getContentAsString().split("\"")[3];
        assertEquals("ravi", jwtService.getUsername(token));
    }

    @Test
    void wrongPasswordGives401() throws Exception {
        // given
        String json = "{\"username\":\"ravi\",\"password\":\"wrong\"}";

        // when
        MockHttpServletResponse response = login(json);

        // then
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("Wrong username or password"));
    }

    @Test
    void wrongUsernameGives401WithTheSameMessage() throws Exception {
        // given
        String json = "{\"username\":\"kumar\",\"password\":\"secret123\"}";

        // when
        MockHttpServletResponse response = login(json);

        // then
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("Wrong username or password"));
    }

    @Test
    void emptyPasswordGives400() throws Exception {
        // given
        String json = "{\"username\":\"ravi\",\"password\":\"\"}";

        // when
        MockHttpServletResponse response = login(json);

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"password\":\"must not be empty\""));
    }

    @Test
    void requestWithoutATokenGives401() throws Exception {
        // given
        String url = "/api/connections";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("Please log in"));
    }

    @Test
    void requestWithABadTokenGives401() throws Exception {
        // given
        String badToken = "hello";

        // when
        MockHttpServletResponse response = send(
                get("/api/connections").header("Authorization", "Bearer " + badToken));

        // then
        assertEquals(401, response.getStatus());
    }

    @Test
    void requestWithAGoodTokenGives200() throws Exception {
        // given
        String token = jwtService.createToken("ravi");

        // when
        MockHttpServletResponse response = send(
                get("/api/connections").header("Authorization", "Bearer " + token));

        // then
        assertEquals(200, response.getStatus());
    }

    @Test
    void healthNeedsNoToken() throws Exception {
        // given
        String url = "/actuator/health";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(200, response.getStatus());
    }

    private MockHttpServletResponse login(String json) throws Exception {
        return send(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private MockHttpServletResponse send(RequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn().getResponse();
    }
}
