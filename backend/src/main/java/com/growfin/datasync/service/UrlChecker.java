package com.growfin.datasync.service;

import com.growfin.datasync.exception.InvalidConnectionException;
import java.net.URI;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Without this, a user could make our server call any address, even private
 * ones.
 */
// url valid ? and url safe ?
@Component
public class UrlChecker {

    private final List<String> allowedHosts;

    /** The list comes from partner.allowed-hosts in application.yml. */
    public UrlChecker(@Value("${partner.allowed-hosts}") List<String> allowedHosts) {
        this.allowedHosts = allowedHosts;
    }

    public void check(String baseUrl, String resourcePath) {
        String url = baseUrl.toLowerCase();
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new InvalidConnectionException("baseUrl", "must start with http:// or https://");
        }
        if (!allowedHosts.contains(readHost(url))) {
            throw new InvalidConnectionException("baseUrl", "this host is not allowed");
        }
        // baseUrl + ".evil.com" would be a different host, so the path must start with
        // /
        if (!resourcePath.startsWith("/")) {
            throw new InvalidConnectionException("resourcePath", "must start with /");
        }
    }

    /** https://partner.com/api gives partner.com */
    private String readHost(String url) {
        try {
            return String.valueOf(URI.create(url).getHost());
        } catch (IllegalArgumentException e) {
            throw new InvalidConnectionException("baseUrl", "is not a valid URL");
        }
    }
}
