package com.growfin.datasync.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.growfin.datasync.dto.request.MappingRequest;
import com.growfin.datasync.dto.response.PreviewResponse;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.exception.ConnectionNotFoundException;
import com.growfin.datasync.mapping.FieldMapper;
import com.growfin.datasync.partner.PartnerClient;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/** Shows one partner record before and after mapping. Saves nothing. */
@Service
public class PreviewService {

    private final ConnectionRepository connectionRepository;
    private final FieldMappingRepository mappingRepository;
    private final MappingService mappingService;
    private final PartnerClient partnerClient;
    private final FieldMapper fieldMapper;

    public PreviewService(
            ConnectionRepository connectionRepository,
            FieldMappingRepository mappingRepository,
            MappingService mappingService,
            PartnerClient partnerClient,
            FieldMapper fieldMapper) {
        this.connectionRepository = connectionRepository;
        this.mappingRepository = mappingRepository;
        this.mappingService = mappingService;
        this.partnerClient = partnerClient;
        this.fieldMapper = fieldMapper;
    }

    /** Uses the saved mappings. */
    public PreviewResponse previewSaved(Long connectionId) {
        Connection connection = find(connectionId);
        return preview(connection, mappingRepository.findByConnectionIdOrderById(connectionId));
    }

    /** Uses mappings from the editor that are not saved yet. */
    public PreviewResponse previewUnsaved(Long connectionId, List<MappingRequest> rows) {
        Connection connection = find(connectionId);
        mappingService.checkRows(rows, connection.getExternalKeyField());
        List<FieldMapping> mappings = new ArrayList<>();
        for (MappingRequest row : rows) {
            mappings.add(new FieldMapping(
                    connectionId, row.externalField(), row.localField(), row.transform()));
        }
        return preview(connection, mappings);
    }

    private PreviewResponse preview(Connection connection, List<FieldMapping> mappings) {
        List<JsonNode> records = partnerClient.fetchPage(connection, 1);
        if (records.isEmpty()) {
            return new PreviewResponse(null, null);
        }
        JsonNode first = records.get(0);
        return new PreviewResponse(first, fieldMapper.map(first, mappings));
    }

    private Connection find(Long connectionId) {
        return connectionRepository.findById(connectionId)
                .orElseThrow(() -> new ConnectionNotFoundException(connectionId));
    }
}
