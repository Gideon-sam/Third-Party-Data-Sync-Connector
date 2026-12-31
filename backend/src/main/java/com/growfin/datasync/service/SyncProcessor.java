package com.growfin.datasync.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.exception.ConnectionNotFoundException;
import com.growfin.datasync.exception.PermanentPartnerException;
import com.growfin.datasync.mapping.FieldMapper;
import com.growfin.datasync.mapping.MappedRecord;
import com.growfin.datasync.partner.PartnerClient;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Does one sync: get a page, map it, save it, until a page is empty. */
@Service
public class SyncProcessor {

    private final ConnectionRepository connectionRepository;
    private final FieldMappingRepository mappingRepository;
    private final PartnerClient partnerClient;
    private final FieldMapper fieldMapper;
    private final RecordWriter recordWriter;
    private final RunFinisher runFinisher;
    private final int maxPages;

    public SyncProcessor(
            ConnectionRepository connectionRepository,
            FieldMappingRepository mappingRepository,
            PartnerClient partnerClient,
            FieldMapper fieldMapper,
            RecordWriter recordWriter,
            RunFinisher runFinisher,
            @Value("${sync.max-pages}") int maxPages) {
        this.connectionRepository = connectionRepository;
        this.mappingRepository = mappingRepository;
        this.partnerClient = partnerClient;
        this.fieldMapper = fieldMapper;
        this.recordWriter = recordWriter;
        this.runFinisher = runFinisher;
        this.maxPages = maxPages;
    }

    /** Starts at page 1, or after the last saved page if this is a retry. */
    public void process(SyncRun run) {
        Long connectionId = run.getConnectionId();
        Connection connection = connectionRepository.findById(connectionId)
                .orElseThrow(() -> new ConnectionNotFoundException(connectionId));
        List<FieldMapping> mappings = mappingRepository.findByConnectionIdOrderById(connectionId);

        int page = run.getLastPage() + 1;
        List<JsonNode> pageBefore = List.of();

        /*
         * loop rus until
         * - The partner returns an empty page.
         * - A page validation fails.
         * - Another worker has already processed the page.
         * - An exception occurs.
         * 
         */

        while (true) {
            List<JsonNode> records = partnerClient.fetchPage(connection, page);
            if (records.isEmpty()) {
                runFinisher.markDone(run.getId(), run.getJobSeq());
                return;
            }
            checkPartnerIsNotLooping(page, records, pageBefore);

            boolean saved = recordWriter.savePage(
                    run.getId(), run.getJobSeq(), page, mapAll(records, mappings));
            if (!saved) {
                return; // another worker has this run now
            }
            pageBefore = records;
            page++;
        }
    }

    /**
     * Without this, a partner that never sends an empty page would keep us busy
     * forever.
     */
    private void checkPartnerIsNotLooping(int page, List<JsonNode> records, List<JsonNode> pageBefore) {
        if (page > maxPages) {
            throw new PermanentPartnerException("The partner has more than " + maxPages + " pages");
        }
        if (records.equals(pageBefore)) {
            throw new PermanentPartnerException("Page " + page + " is the same as the page before it");
        }
    }

    private List<MappedRecord> mapAll(List<JsonNode> records, List<FieldMapping> mappings) {
        List<MappedRecord> mapped = new ArrayList<>();
        for (JsonNode record : records) {
            mapped.add(fieldMapper.map(record, mappings));
        }
        return mapped;
    }
}
