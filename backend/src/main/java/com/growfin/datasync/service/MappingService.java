package com.growfin.datasync.service;

import com.growfin.datasync.dto.request.MappingRequest;
import com.growfin.datasync.dto.response.MappingResponse;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.entity.enums.Transform;
import com.growfin.datasync.exception.ConnectionNotFoundException;
import com.growfin.datasync.exception.InvalidMappingException;
import com.growfin.datasync.exception.SyncAlreadyRunningException;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reads and saves the mappings of one connection. */
@Service
public class MappingService {

    private final ConnectionRepository connectionRepository;
    private final FieldMappingRepository mappingRepository;
    private final SyncRunRepository runRepository;

    public MappingService(
            ConnectionRepository connectionRepository,
            FieldMappingRepository mappingRepository,
            SyncRunRepository runRepository) {
        this.connectionRepository = connectionRepository;
        this.mappingRepository = mappingRepository;
        this.runRepository = runRepository;
    }

    // -----------------------------------
    public List<MappingResponse> get(Long connectionId) {
        if (!connectionRepository.existsById(connectionId)) {
            throw new ConnectionNotFoundException(connectionId);
        }
        List<MappingResponse> responses = new ArrayList<>();
        for (FieldMapping mapping : mappingRepository.findByConnectionIdOrderById(connectionId)) {
            responses.add(new MappingResponse(
                    mapping.getExternalField(), mapping.getLocalField(), mapping.getTransform()));
        }
        return responses;
    }

    /*
     * [
     * {
     * "externalField": "id",
     * "localField": "external_id",
     * "transform": "none"
     * },
     * {
     * "externalField": "email",
     * "localField": "email",
     * "transform": "lower"
     * },
     * {
     * "externalField": "address.city",
     * "localField": "city",
     * "transform": "trim"
     * }
     * ]
     */
    // ----------------------------------------

    /** Replaces all old mappings with the new ones. */
    // rows = new input of mappings from admin from react
    @Transactional
    public List<MappingResponse> save(Long connectionId, List<MappingRequest> rows) {
        // While we hold the lock, no new sync can start for this connection
        Connection connection = connectionRepository.findByIdForUpdate(connectionId)
                .orElseThrow(() -> new ConnectionNotFoundException(connectionId));
        if (runRepository.existsByConnectionIdAndStatus(connectionId, RunStatus.RUNNING)) {
            throw new SyncAlreadyRunningException(connectionId);
        }
        checkRows(rows, connection.getExternalKeyField());

        mappingRepository.deleteByConnectionId(connectionId);
        for (MappingRequest row : rows) {
            mappingRepository.save(new FieldMapping(
                    connectionId, row.externalField(), row.localField(), row.transform()));
        }
        return get(connectionId);
    }

    // duplicate mappings are rejected.
    //
    /*
     * Partner field Local field
     * email-email
     * work_email-email --> exception
     * 
     */

    /*
     * 
     * externalField = "id"
     * localField = EXTERNAL_ID
     * keyField = "id"
     * 
     * id -> EXTERNAL_ID (no issues)'
     * 
     * externalField = "customer_code"
     * localField = EXTERNAL_ID
     * keyField = "id"
     * 
     * customer_code -> EXTERNAL_ID
     * 
     * 
     * usedFields = {
     * EXTERNAL_ID,
     * EMAIL,
     * CITY
     * } ok
     * 
     * but
     * 
     * usedFields = {
     * EMAIL,
     * NAME,
     * CITY
     * } fails (there is no external id)
     * 
     * This condition ensures that the admin
     * cannot save mappings without mapping the partner's configured
     * unique key field to our local external_id field.
     * 
     * 
     * 
     */
    public void checkRows(List<MappingRequest> rows, String keyField) {
        Set<LocalField> usedFields = new HashSet<>();
        for (MappingRequest row : rows) {
            if (!usedFields.add(row.localField())) {
                throw new InvalidMappingException(nameOf(row.localField()) + " is mapped more than once");
            }
            if (row.localField() == LocalField.EXTERNAL_ID && !row.externalField().equals(keyField)) {
                throw new InvalidMappingException("external_id must use the key field " + keyField);
            }
            checkTransform(row);
        }
        if (!usedFields.contains(LocalField.EXTERNAL_ID)) {
            throw new InvalidMappingException("The key field " + keyField + " must be mapped to external_id");
        }
    }

    private void checkTransform(MappingRequest row) {
        if (row.transform() == Transform.TO_NUMBER && row.localField() != LocalField.AMOUNT) {
            throw new InvalidMappingException("to_number can only be used for amount");
        }
        if (row.transform() == Transform.TO_DATE && row.localField() != LocalField.JOINED_ON) {
            throw new InvalidMappingException("to_date can only be used for joined_on");
        }
        if (row.localField() == LocalField.AMOUNT && row.transform() != Transform.TO_NUMBER) {
            throw new InvalidMappingException("amount must use to_number");
        }
        if (row.localField() == LocalField.JOINED_ON && row.transform() != Transform.TO_DATE) {
            throw new InvalidMappingException("joined_on must use to_date");
        }
    }

    private String nameOf(LocalField field) {
        return field.name().toLowerCase();
    }
}
