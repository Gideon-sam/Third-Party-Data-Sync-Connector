package com.growfin.datasync.service;

import com.growfin.datasync.dto.request.ConnectionRequest;
import com.growfin.datasync.dto.response.ConnectionResponse;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.exception.ConnectionNotFoundException;
import com.growfin.datasync.exception.KeyFieldLockedException;
import com.growfin.datasync.exception.SyncAlreadyRunningException;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.repository.SyncedRecordRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Adds, reads, edits and deletes connections, and checks our rules. */
@Service
public class ConnectionService {

    private final ConnectionRepository connectionRepository;
    private final SyncedRecordRepository recordRepository;
    private final SyncRunRepository runRepository;
    private final RunService runService;
    private final UrlChecker urlChecker;

    public ConnectionService(
            ConnectionRepository connectionRepository,
            SyncedRecordRepository recordRepository,
            SyncRunRepository runRepository,
            RunService runService,
            UrlChecker urlChecker) {
        this.connectionRepository = connectionRepository;
        this.recordRepository = recordRepository;
        this.runRepository = runRepository;
        this.runService = runService;
        this.urlChecker = urlChecker;
    }

    // create connection
    public ConnectionResponse create(ConnectionRequest request) {
        urlChecker.check(request.baseUrl(), request.resourcePath());
        Connection connection = new Connection();
        copyFields(request, connection);
        return toResponse(connectionRepository.save(connection));
    }

    /** Newest first. Page numbers start at 0. */
    public Page<ConnectionResponse> list(int page, int size) {
        PageRequest newestFirst = PageRequest.of(page, size, Sort.by("id").descending());
        return connectionRepository.findAll(newestFirst).map(this::toResponse);
    }

    public ConnectionResponse get(Long id) {
        Connection connection = connectionRepository.findById(id)
                .orElseThrow(() -> new ConnectionNotFoundException(id));
        return toResponse(connection);
    }

    @Transactional
    public ConnectionResponse update(Long id, ConnectionRequest request) {
        urlChecker.check(request.baseUrl(), request.resourcePath());
        Connection connection = lock(id);
        // if external_id = id ---> external_id = customer_id
        if (!connection.getExternalKeyField().equals(request.externalKeyField())) {
            checkKeyFieldCanChange(id);
        }
        copyFields(request, connection);
        return toResponse(connectionRepository.save(connection));
    }

    /**
     * MySQL also deletes its mappings, records, runs and errors (ON DELETE
     * CASCADE).
     */
    @Transactional
    public void delete(Long id) {
        Connection connection = lock(id);
        checkNotRunning(id);
        connectionRepository.delete(connection);
    }

    /** While we hold the lock, no new sync can start for this connection. */
    // pessimistic lock
    private Connection lock(Long id) {
        return connectionRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ConnectionNotFoundException(id));
    }

    private void checkNotRunning(Long id) {
        if (runRepository.existsByConnectionIdAndStatus(id, RunStatus.RUNNING)) {
            throw new SyncAlreadyRunningException(id);
        }
    }

    private void checkKeyFieldCanChange(Long id) {
        checkNotRunning(id);
        if (recordRepository.existsByConnectionId(id)) {
            throw new KeyFieldLockedException(id);
        }
    }

    private void copyFields(ConnectionRequest request, Connection connection) {
        connection.setName(request.name());
        connection.setBaseUrl(request.baseUrl());
        connection.setResourcePath(request.resourcePath());
        connection.setExternalKeyField(request.externalKeyField());
        connection.setIntervalMinutes(request.intervalMinutes());
        connection.setActive(request.active());
    }

    private ConnectionResponse toResponse(Connection connection) {
        return new ConnectionResponse(
                connection.getId(),
                connection.getName(),
                connection.getBaseUrl(),
                connection.getResourcePath(),
                connection.getExternalKeyField(),
                connection.getIntervalMinutes(),
                connection.isActive(),
                connection.getLastSyncAt(),
                runService.getLastRun(connection.getId()));
    }
}
