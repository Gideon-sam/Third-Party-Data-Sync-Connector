package com.growfin.datasync.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class GlobalExceptionHandlerTest {

    // Sends requests to FakeController without starting a real server
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FakeController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void emptyNameGives400WithTheFieldName() throws Exception {
        // given
        String json = "{\"name\":\"\"}";

        // when
        MockHttpServletResponse response = send(
                post("/fake").contentType(MediaType.APPLICATION_JSON).content(json));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"status\":400"));
        assertTrue(response.getContentAsString().contains("Please check the form"));
        assertTrue(response.getContentAsString().contains("\"name\":\"must not be empty\""));
    }

    @Test
    void brokenJsonGives400() throws Exception {
        // given
        String json = "{broken";

        // when
        MockHttpServletResponse response = send(
                post("/fake").contentType(MediaType.APPLICATION_JSON).content(json));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("The request body is missing or not valid"));
    }

    @Test
    void textInsteadOfNumberGives400() throws Exception {
        // given
        String url = "/fake/number/abc";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"id\":\"is not valid\""));
    }

    @Test
    void invalidMappingGives400() throws Exception {
        // given
        String url = "/fake/bad-mapping";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("The key field is not mapped"));
    }

    @Test
    void unknownConnectionGives404() throws Exception {
        // given
        String url = "/fake/no-connection";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(404, response.getStatus());
        assertTrue(response.getContentAsString().contains("Connection 99 not found"));
        assertTrue(response.getContentAsString().contains("\"fieldErrors\":{}"));
    }

    @Test
    void unknownRunGives404() throws Exception {
        // given
        String url = "/fake/no-run";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(404, response.getStatus());
        assertTrue(response.getContentAsString().contains("Run 99 not found"));
    }

    @Test
    void runningSyncGives409() throws Exception {
        // given
        String url = "/fake/already-running";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(409, response.getStatus());
        assertTrue(response.getContentAsString().contains("A sync is already running for connection 2"));
    }

    @Test
    void hostNotAllowedGives400WithTheFieldName() throws Exception {
        // given
        String url = "/fake/bad-host";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"baseUrl\":\"this host is not allowed\""));
    }

    @Test
    void lockedKeyFieldGives409() throws Exception {
        // given
        String url = "/fake/key-locked";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(409, response.getStatus());
        assertTrue(response.getContentAsString().contains("The key field of connection 2 cannot change"));
    }

    @Test
    void wrongMethodGives405() throws Exception {
        // given: /fake accepts only POST
        String url = "/fake";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(405, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"status\":405"));
    }

    @Test
    void plainTextInsteadOfJsonGives415() throws Exception {
        // given
        String text = "hello";

        // when
        MockHttpServletResponse response = send(
                post("/fake").contentType(MediaType.TEXT_PLAIN).content(text));

        // then
        assertEquals(415, response.getStatus());
        assertTrue(response.getContentAsString().contains("Please send JSON"));
    }

    @Test
    void partnerErrorGives502() throws Exception {
        // given
        String url = "/fake/partner-down";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(502, response.getStatus());
        assertTrue(response.getContentAsString().contains("The partner did not answer in time"));
    }

    @Test
    void unexpectedErrorGives500WithoutDetails() throws Exception {
        // given
        String url = "/fake/crash";

        // when
        MockHttpServletResponse response = send(get(url));

        // then
        assertEquals(500, response.getStatus());
        assertTrue(response.getContentAsString().contains("Something went wrong, try again"));
        assertFalse(response.getContentAsString().contains("secret detail"));
    }

    private MockHttpServletResponse send(RequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn().getResponse();
    }
}
