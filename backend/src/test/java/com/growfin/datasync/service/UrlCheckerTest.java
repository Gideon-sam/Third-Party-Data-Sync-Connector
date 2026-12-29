package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.growfin.datasync.exception.InvalidConnectionException;
import java.util.List;
import org.junit.jupiter.api.Test;

class UrlCheckerTest {

    private final UrlChecker urlChecker = new UrlChecker(List.of("partner.com"));

    @Test
    void allowedHostIsAccepted() {
        // given
        String baseUrl = "https://partner.com";

        // when, then
        assertDoesNotThrow(() -> urlChecker.check(baseUrl, "/users"));
    }

    @Test
    void capitalLettersInTheHostAreAccepted() {
        // given
        String baseUrl = "https://Partner.com";

        // when, then
        assertDoesNotThrow(() -> urlChecker.check(baseUrl, "/users"));
    }

    @Test
    void otherHostIsRefused() {
        // given
        String baseUrl = "https://evil.com";

        // when
        InvalidConnectionException error = assertThrows(
                InvalidConnectionException.class, () -> urlChecker.check(baseUrl, "/users"));

        // then
        assertEquals("baseUrl", error.getField());
        assertEquals("this host is not allowed", error.getMessage());
    }

    @Test
    void allowedNameBeforeTheRealHostIsRefused() {
        // given: the real host here is evil.com
        String baseUrl = "https://partner.com@evil.com";

        // when
        InvalidConnectionException error = assertThrows(
                InvalidConnectionException.class, () -> urlChecker.check(baseUrl, "/users"));

        // then
        assertEquals("this host is not allowed", error.getMessage());
    }

    @Test
    void urlWithoutAHostIsRefused() {
        // given
        String baseUrl = "https:///users";

        // when
        InvalidConnectionException error = assertThrows(
                InvalidConnectionException.class, () -> urlChecker.check(baseUrl, "/users"));

        // then
        assertEquals("this host is not allowed", error.getMessage());
    }

    @Test
    void ftpUrlIsRefused() {
        // given
        String baseUrl = "ftp://partner.com";

        // when
        InvalidConnectionException error = assertThrows(
                InvalidConnectionException.class, () -> urlChecker.check(baseUrl, "/users"));

        // then
        assertEquals("must start with http:// or https://", error.getMessage());
    }

    @Test
    void urlWithASpaceIsRefused() {
        // given
        String baseUrl = "https://bad url";

        // when
        InvalidConnectionException error = assertThrows(
                InvalidConnectionException.class, () -> urlChecker.check(baseUrl, "/users"));

        // then
        assertEquals("is not a valid URL", error.getMessage());
    }

    @Test
    void pathWithoutSlashIsRefused() {
        // given: together they would become https://partner.com.evil.com
        String resourcePath = ".evil.com";

        // when
        InvalidConnectionException error = assertThrows(
                InvalidConnectionException.class, () -> urlChecker.check("https://partner.com", resourcePath));

        // then
        assertEquals("resourcePath", error.getField());
    }
}
