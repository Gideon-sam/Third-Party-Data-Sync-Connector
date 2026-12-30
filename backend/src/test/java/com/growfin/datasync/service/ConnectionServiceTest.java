package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.growfin.datasync.dto.request.ConnectionRequest;
import com.growfin.datasync.dto.response.ConnectionResponse;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.enums.RunStatus;
import com.growfin.datasync.exception.ConnectionNotFoundException;
import com.growfin.datasync.exception.InvalidConnectionException;
import com.growfin.datasync.exception.KeyFieldLockedException;
import com.growfin.datasync.exception.SyncAlreadyRunningException;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.SyncRunRepository;
import com.growfin.datasync.repository.SyncedRecordRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ConnectionServiceTest {

    // Fake repositories, so these tests need no database
    private final ConnectionRepository connections = mock(ConnectionRepository.class);
    private final SyncedRecordRepository records = mock(SyncedRecordRepository.class);
    private final SyncRunRepository runs = mock(SyncRunRepository.class);

    private final RunService runService = mock(RunService.class);

    private final UrlChecker urlChecker = new UrlChecker(List.of("partner.com"));
    private final ConnectionService service = new ConnectionService(
            connections, records, runs, runService, urlChecker);

    @Test
    void createSavesTheConnection() {
        // given
        ConnectionRequest request = request("https://partner.com", "/users", "id");
        when(connections.save(any())).thenAnswer(call -> call.getArgument(0));

        // when
        ConnectionResponse response = service.create(request);

        // then
        assertEquals("Ravi Shop", response.name());
        assertEquals("https://partner.com", response.baseUrl());
        assertEquals("/users", response.resourcePath());
        assertEquals("id", response.externalKeyField());
        assertEquals(60, response.intervalMinutes());
        assertEquals(true, response.active());
    }

    @Test
    void connectionWithAWrongHostIsNotSaved() {
        // given
        ConnectionRequest request = request("https://ev.com", "/users", "id");

        // when
        assertThrows(InvalidConnectionException.class, () -> service.create(request));

        // then
        verify(connections, never()).save(any());
    }

    @Test
    void getUnknownConnectionIsRefused() {
        // given
        when(connections.findById(99L)).thenReturn(Optional.empty());

        // when
        ConnectionNotFoundException error = assertThrows(ConnectionNotFoundException.class, () -> service.get(99L));

        // then
        assertEquals("Connection 99 not found", error.getMessage());
    }

    @Test
    void updateToAHostThatIsNotAllowedIsRefused() {
        // given
        when(connections.findByIdForUpdate(2L)).thenReturn(Optional.of(savedConnection()));
        ConnectionRequest request = request("https://evil.com", "/users", "id");

        // when
        assertThrows(InvalidConnectionException.class, () -> service.update(2L, request));

        // then
        verify(connections, never()).save(any());
    }

    @Test
    void keyFieldCanChangeWhenThereAreNoRecords() {
        // given
        when(connections.findByIdForUpdate(2L)).thenReturn(Optional.of(savedConnection()));
        when(connections.save(any())).thenAnswer(call -> call.getArgument(0));
        ConnectionRequest request = request("https://partner.com", "/users", "email");

        // when
        ConnectionResponse response = service.update(2L, request);

        // then
        assertEquals("email", response.externalKeyField());
    }

    @Test
    void keyFieldCannotChangeWhenRecordsExist() {
        // given
        when(connections.findByIdForUpdate(2L)).thenReturn(Optional.of(savedConnection()));
        when(records.existsByConnectionId(2L)).thenReturn(true);
        ConnectionRequest request = request("https://partner.com", "/users", "email");

        // when
        assertThrows(KeyFieldLockedException.class, () -> service.update(2L, request));

        // then
        verify(connections, never()).save(any());
    }

    @Test
    void keyFieldCannotChangeDuringASync() {
        // given
        when(connections.findByIdForUpdate(2L)).thenReturn(Optional.of(savedConnection()));
        when(runs.existsByConnectionIdAndStatus(2L, RunStatus.RUNNING)).thenReturn(true);
        ConnectionRequest request = request("https://partner.com", "/users", "email");

        // when
        assertThrows(SyncAlreadyRunningException.class, () -> service.update(2L, request));

        // then
        verify(connections, never()).save(any());
    }

    @Test
    void otherFieldsCanChangeWhenRecordsExist() {
        // given: the key field stays "id", only the path changes
        when(connections.findByIdForUpdate(2L)).thenReturn(Optional.of(savedConnection()));
        when(connections.save(any())).thenAnswer(call -> call.getArgument(0));
        when(records.existsByConnectionId(2L)).thenReturn(true);
        ConnectionRequest request = request("https://partner.com", "/customers", "id");

        // when
        ConnectionResponse response = service.update(2L, request);

        // then
        assertEquals("/customers", response.resourcePath());
    }

    @Test
    void deleteRemovesTheConnection() {
        // given
        Connection connection = savedConnection();
        when(connections.findByIdForUpdate(2L)).thenReturn(Optional.of(connection));

        // when
        service.delete(2L);

        // then
        verify(connections).delete(connection);
    }

    @Test
    void deleteDuringASyncIsRefused() {
        // given
        when(connections.findByIdForUpdate(2L)).thenReturn(Optional.of(savedConnection()));
        when(runs.existsByConnectionIdAndStatus(2L, RunStatus.RUNNING)).thenReturn(true);

        // when
        assertThrows(SyncAlreadyRunningException.class, () -> service.delete(2L));

        // then
        verify(connections, never()).delete(any());
    }

    private static ConnectionRequest request(String baseUrl, String path, String keyField) {
        return new ConnectionRequest("Ravi Shop", baseUrl, path, keyField, 60, true);
    }

    private static Connection savedConnection() {
        Connection connection = new Connection();
        connection.setName("Ravi Shop");
        connection.setBaseUrl("https://partner.com");
        connection.setResourcePath("/users");
        connection.setExternalKeyField("id");
        return connection;
    }
}
