package com.growfin.datasync.mapping;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** A partner record after mapping. If errors is not empty, the record must not be saved. */
public record MappedRecord(
        String externalId,
        String name,
        String email,
        String city,
        String company,
        BigDecimal amount,
        LocalDate joinedOn,
        List<String> errors) {
}
