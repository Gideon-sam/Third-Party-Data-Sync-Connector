package com.growfin.datasync.exception;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

class GlobalExceptionHandlerTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FakeController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void wrongFieldGives400WithTheFieldName() throws Exception {
        mvc.perform(post("/fake").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Please check the form"))
                .andExpect(jsonPath("$.fieldErrors.name").value("must not be empty"));
    }

    @Test
    void brokenJsonGives400() throws Exception {
        mvc.perform(post("/fake").contentType(MediaType.APPLICATION_JSON).content("{broken"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The request body is missing or not valid"));
    }

    @Test
    void textInsteadOfNumberGives400() throws Exception {
        mvc.perform(get("/fake/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.id").value("is not valid"));
    }

    @Test
    void invalidMappingGives400() throws Exception {
        mvc.perform(get("/fake/400"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("The key field is not mapped"));
    }

    @Test
    void unknownConnectionAndRunGive404() throws Exception {
        mvc.perform(get("/fake/404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Connection 404 not found"))
                .andExpect(jsonPath("$.fieldErrors").isEmpty());
        mvc.perform(get("/fake/405"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Run 405 not found"));
    }

    @Test
    void runningSyncGives409() throws Exception {
        mvc.perform(get("/fake/409"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A sync is already running for connection 409"));
    }

    @Test
    void wrongMethodGives405() throws Exception {
        mvc.perform(get("/fake"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }

    @Test
    void wrongMediaTypeGives415() throws Exception {
        mvc.perform(post("/fake").contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message").value("Please send JSON"));
    }

    @Test
    void unexpectedErrorGives500WithoutDetails() throws Exception {
        mvc.perform(get("/fake/500"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Something went wrong, try again"))
                .andExpect(content().string(not(containsString("secret detail"))));
    }

    /** Exists only in this test, to cause each error. */
    @RestController
    static class FakeController {

        record Form(@NotBlank(message = "must not be empty") String name) {
        }

        @PostMapping("/fake")
        void save(@Valid @RequestBody Form form) {
        }

        @GetMapping("/fake/{id}")
        void fail(@PathVariable("id") Long id) {
            switch (id.intValue()) {
                case 400 -> throw new InvalidMappingException("The key field is not mapped");
                case 404 -> throw new ConnectionNotFoundException(id);
                case 405 -> throw new RunNotFoundException(id);
                case 409 -> throw new SyncAlreadyRunningException(id);
                default -> throw new IllegalStateException("secret detail");
            }
        }
    }
}
