package com.growfin.datasync.partner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.growfin.datasync.entity.Connection;
import java.util.List;
import org.junit.jupiter.api.Test;

class MockPartnerClientTest {

    private final PartnerClient partnerClient = new MockPartnerClient();

    @Test
    void firstPageHas3Users() {
        // given
        int page = 1;

        // when
        List<JsonNode> records = partnerClient.fetchPage(new Connection(), page);

        // then
        assertEquals(3, records.size());
        assertEquals("Ravi", records.get(0).get("name").asText());
        assertEquals("Madurai", records.get(0).get("address").get("city").asText());
    }

    @Test
    void secondPageIsEmpty() {
        // given
        int page = 2;

        // when
        List<JsonNode> records = partnerClient.fetchPage(new Connection(), page);

        // then
        assertTrue(records.isEmpty());
    }
}
