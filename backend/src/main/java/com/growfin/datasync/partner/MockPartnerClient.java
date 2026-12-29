package com.growfin.datasync.partner;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.growfin.datasync.entity.Connection;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** A pretend partner with 3 users, for tests and for work without internet. */
@Component
@ConditionalOnProperty(name = "partner.client", havingValue = "mock")
public class MockPartnerClient implements PartnerClient {

    @Override
    public List<JsonNode> fetchPage(Connection connection, int page) {
        if (page > 1) {
            return List.of();
        }
        return List.of(
                user(1, "Ravi", "RAVI@gmail.com", "Madurai"),
                user(2, "Priya", "priya@gmail.com", "Chennai"),
                user(3, "Kumar", "kumar@gmail.com", "Salem"));
    }

    private JsonNode user(int id, String name, String email, String city) {
        ObjectNode user = JsonNodeFactory.instance.objectNode();
        user.put("id", id);
        user.put("name", name);
        user.put("email", email);
        user.putObject("address").put("city", city);
        return user;
    }
}
