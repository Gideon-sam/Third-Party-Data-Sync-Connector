package com.growfin.datasync.partner;

import com.fasterxml.jackson.databind.JsonNode;
import com.growfin.datasync.entity.Connection;
import java.util.List;

/** Gets records from a partner. The setting partner.client chooses the real one or the mock. */
public interface PartnerClient {

    /**
     * Gives one page of records. Pages start at 1, and an empty list means there are no more.
     * Throws TemporaryPartnerException or PermanentPartnerException.
     */
    List<JsonNode> fetchPage(Connection connection, int page);
}
