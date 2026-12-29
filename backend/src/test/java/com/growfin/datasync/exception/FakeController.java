package com.growfin.datasync.exception;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Only for GlobalExceptionHandlerTest. Each URL causes one error. */
@RestController
class FakeController {

    @PostMapping("/fake")
    void save(@Valid @RequestBody FakeForm form) {
    }

    @GetMapping("/fake/number/{id}")
    void needsNumber(@PathVariable("id") Long id) {
    }

    @GetMapping("/fake/bad-mapping")
    void badMapping() {
        throw new InvalidMappingException("The key field is not mapped");
    }

    @GetMapping("/fake/no-connection")
    void noConnection() {
        throw new ConnectionNotFoundException(99L);
    }

    @GetMapping("/fake/no-run")
    void noRun() {
        throw new RunNotFoundException(99L);
    }

    @GetMapping("/fake/already-running")
    void alreadyRunning() {
        throw new SyncAlreadyRunningException(2L);
    }

    @GetMapping("/fake/bad-host")
    void badHost() {
        throw new InvalidConnectionException("baseUrl", "this host is not allowed");
    }

    @GetMapping("/fake/key-locked")
    void keyLocked() {
        throw new KeyFieldLockedException(2L);
    }

    @GetMapping("/fake/partner-down")
    void partnerDown() {
        throw new TemporaryPartnerException("The partner did not answer in time");
    }

    @GetMapping("/fake/crash")
    void crash() {
        throw new IllegalStateException("secret detail");
    }
}

record FakeForm(@NotBlank(message = "must not be empty") String name) {
}
