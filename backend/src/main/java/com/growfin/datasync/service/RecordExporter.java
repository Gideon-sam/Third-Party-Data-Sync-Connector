package com.growfin.datasync.service;

import com.growfin.datasync.entity.SyncedRecord;
import com.growfin.datasync.exception.ConnectionNotFoundException;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.SyncedRecordRepository;
import org.springframework.stereotype.Service;

/** Makes a CSV file with all saved records of one connection. */
@Service
public class RecordExporter {

    private final ConnectionRepository connectionRepository;
    private final SyncedRecordRepository recordRepository;

    public RecordExporter(ConnectionRepository connectionRepository, SyncedRecordRepository recordRepository) {
        this.connectionRepository = connectionRepository;
        this.recordRepository = recordRepository;
    }

    public String toCsv(Long connectionId) {
        if (!connectionRepository.existsById(connectionId)) {
            throw new ConnectionNotFoundException(connectionId);
        }
        StringBuilder csv = new StringBuilder("external_id,name,email,city,company,amount,joined_on\n");
        for (SyncedRecord record : recordRepository.findByConnectionIdOrderById(connectionId)) {
            csv.append(text(record.getExternalId())).append(',')
                    .append(text(record.getName())).append(',')
                    .append(text(record.getEmail())).append(',')
                    .append(text(record.getCity())).append(',')
                    .append(text(record.getCompany())).append(',')
                    .append(record.getAmount() == null ? "" : record.getAmount()).append(',')
                    .append(record.getJoinedOn() == null ? "" : record.getJoinedOn()).append('\n');
        }
        return csv.toString();
    }

    /** Quotes keep a comma inside one cell. */
    private String text(String value) {
        if (value == null) {
            return "";
        }
        // Excel runs a text like =1+1 as a formula. A ' in front stops that
        if (value.startsWith("=") || value.startsWith("+") || value.startsWith("-") || value.startsWith("@")) {
            value = "'" + value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
