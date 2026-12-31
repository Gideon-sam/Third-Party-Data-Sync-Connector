package com.growfin.datasync.partner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.exception.PermanentPartnerException;
import com.growfin.datasync.exception.TemporaryPartnerException;
import com.growfin.datasync.service.UrlChecker;
import java.io.IOException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Calls the real partner over HTTP. */
@Component
@ConditionalOnProperty(name = "partner.client", havingValue = "http")
public class HttpPartnerClient implements PartnerClient {

    private final PartnerRateLimiter rateLimiter;
    private final UrlChecker urlChecker;
    private final int pageSize;
    private final RestClient restClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public HttpPartnerClient(
            PartnerRateLimiter rateLimiter,
            UrlChecker urlChecker,
            @Value("${partner.page-size}") int pageSize,
            @Value("${partner.timeout-seconds}") int timeoutSeconds) {
        this.rateLimiter = rateLimiter;
        this.urlChecker = urlChecker;
        this.pageSize = pageSize;
        this.restClient = createRestClient(Duration.ofSeconds(timeoutSeconds));
    }

    @Override
    public List<JsonNode> fetchPage(Connection connection, int page) {
        urlChecker.check(connection.getBaseUrl(), connection.getResourcePath());
        // https://jsonplaceholder.typicode.com/users?_page=1&_limit=100
        String url = connection.getBaseUrl() + connection.getResourcePath() + "?_page={page}&_limit={size}";
        rateLimiter.waitForTurn();
        return readList(call(url, page));
    }

    private byte[] call(String url, int page) {
        try {
            return restClient.get().uri(url, page, pageSize).retrieve().body(byte[].class);
        } catch (HttpStatusCodeException e) {
            throw errorFor(e);
        } catch (RestClientException e) {
            throw new TemporaryPartnerException("The partner did not answer, or the connection was lost");
        }
    }

    /**
     * 429 = too many calls, 5xx = the partner has a problem. Both may be fine again
     * soon.
     */
    private RuntimeException errorFor(HttpStatusCodeException e) {
        int status = e.getStatusCode().value();
        String message = "The partner replied with " + status;
        if (status == 429 || status >= 500) {
            return new TemporaryPartnerException(message, readRetryAfter(e));
        }
        return new PermanentPartnerException(message);
    }

    /** With a 429, a partner can say how many seconds to wait. */
    private int readRetryAfter(HttpStatusCodeException e) {
        String seconds = e.getResponseHeaders().getFirst("Retry-After");
        try {
            return Integer.parseInt(seconds);
        } catch (NumberFormatException notANumber) {
            return 0; // missing, or a date: our own waiting times are fine
        }
    }

    private List<JsonNode> readList(byte[] body) {
        try {
            // raw byte to json tree
            JsonNode json = body == null ? null : objectMapper.readTree(body);
            if (json == null || !json.isArray()) {
                throw new PermanentPartnerException("The partner's answer is not a list");
            }
            List<JsonNode> records = new ArrayList<>();
            json.forEach(records::add);
            return records;
        } catch (IOException e) {
            throw new PermanentPartnerException("The partner's answer is not valid JSON");
        }
    }

    // This is responsible configuring HTTP Client connection

    private RestClient createRestClient(Duration timeout) {
        // A redirect could send us to a host that is not allowed
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        // This line connects Java's HTTP tool to Spring's HTTP tool,
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(timeout);
        return RestClient.builder().requestFactory(requestFactory).build();
    }
}
