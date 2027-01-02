package com.growfin.datasync.controller;

import com.growfin.datasync.service.RecordExporter;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Export CSV. */
@RestController
public class RecordController {

    private final RecordExporter recordExporter;

    public RecordController(RecordExporter recordExporter) {
        this.recordExporter = recordExporter;
    }

    @GetMapping(value = "/api/connections/{id}/records.csv", produces = "text/csv;charset=UTF-8")
    public String exportCsv(@PathVariable Long id) {
        return recordExporter.toCsv(id);
    }
}
