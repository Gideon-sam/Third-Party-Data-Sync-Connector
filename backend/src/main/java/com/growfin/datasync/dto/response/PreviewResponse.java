package com.growfin.datasync.dto.response;

import com.fasterxml.jackson.databind.JsonNode;
import com.growfin.datasync.mapping.MappedRecord;

/** One partner record before and after mapping. Both are null if the partner has no records. */
public record PreviewResponse(JsonNode original, MappedRecord mapped) {
}

//JSON representation of original message + Mapped Record