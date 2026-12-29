package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class MappingServiceTest {

    private static final MappingRequest ID_ROW =
            new MappingRequest("id", LocalField.EXTERNAL_ID, Transform.NONE);
    private static final MappingRequest EMAIL_ROW =
            new MappingRequest("email", LocalField.EMAIL, Transform.LOWER);

    // Fake repositories, so these tests need no database
    private final ConnectionRepository connections = mock(ConnectionRepository.class);
    private final FieldMappingRepository mappings = mock(FieldMappingRepository.class);
    private final SyncRunRepository runs = mock(SyncRunRepository.class);

    private final MappingService service = new MappingService(connections, mappings, runs);

    @BeforeEach
    void connection2UsesIdAsItsKeyField() {
        Connection connection = new Connection();
        connection.setExternalKeyField("id");
        when(connections.findByIdForUpdate(2L)).thenReturn(Optional.of(connection));
        when(connections.existsById(2L)).thenReturn(true);
    }

    @Test
    void getGivesTheSavedMappings() {
        // given
        when(mappings.findByConnectionIdOrderById(2L)).thenReturn(
                List.of(new FieldMapping(2L, "email", LocalField.EMAIL, Transform.LOWER)));

        // when
        List<MappingResponse> found = service.get(2L);

        // then
        assertEquals(List.of(new MappingResponse("email", LocalField.EMAIL, Transform.LOWER)), found);
    }

    @Test
    void getForUnknownConnectionIsRefused() {
        // given
        Long unknownId = 99L;

        // when, then
        assertThrows(ConnectionNotFoundException.class, () -> service.get(unknownId));
    }

    @Test
    void saveDeletesTheOldRowsBeforeSavingTheNewOnes() {
        // given
        List<MappingRequest> rows = List.of(ID_ROW, EMAIL_ROW);

        // when
        service.save(2L, rows);

        // then
        InOrder order = inOrder(mappings);
        order.verify(mappings).deleteByConnectionId(2L);
        order.verify(mappings, times(2)).save(any());
    }

    @Test
    void saveForUnknownConnectionIsRefused() {
        // given
        Long unknownId = 99L;

        // when, then
        assertThrows(ConnectionNotFoundException.class, () -> service.save(unknownId, List.of(ID_ROW)));
    }

    @Test
    void saveDuringASyncIsRefused() {
        // given
        when(runs.existsByConnectionIdAndStatus(2L, RunStatus.RUNNING)).thenReturn(true);

        // when
        assertThrows(SyncAlreadyRunningException.class, () -> service.save(2L, List.of(ID_ROW)));

        // then
        verify(mappings, never()).deleteByConnectionId(any());
    }

    @Test
    void sameFieldTwiceIsRefusedAndOldRowsStay() {
        // given
        List<MappingRequest> rows = List.of(ID_ROW, EMAIL_ROW, EMAIL_ROW);

        // when
        InvalidMappingException error =
                assertThrows(InvalidMappingException.class, () -> service.save(2L, rows));

        // then
        assertEquals("email is mapped more than once", error.getMessage());
        verify(mappings, never()).deleteByConnectionId(any());
    }

    @Test
    void missingExternalIdIsRefused() {
        // given
        List<MappingRequest> rows = List.of(EMAIL_ROW);

        // when
        InvalidMappingException error =
                assertThrows(InvalidMappingException.class, () -> service.save(2L, rows));

        // then
        assertEquals("The key field id must be mapped to external_id", error.getMessage());
    }

    @Test
    void externalIdFromAnotherFieldIsRefused() {
        // given: the key field is "id", not "email"
        List<MappingRequest> rows =
                List.of(new MappingRequest("email", LocalField.EXTERNAL_ID, Transform.NONE));

        // when
        InvalidMappingException error =
                assertThrows(InvalidMappingException.class, () -> service.save(2L, rows));

        // then
        assertEquals("external_id must use the key field id", error.getMessage());
    }

    @Test
    void toNumberForANameIsRefused() {
        // given
        List<MappingRequest> rows =
                List.of(ID_ROW, new MappingRequest("name", LocalField.NAME, Transform.TO_NUMBER));

        // when
        InvalidMappingException error =
                assertThrows(InvalidMappingException.class, () -> service.save(2L, rows));

        // then
        assertEquals("to_number can only be used for amount", error.getMessage());
    }

    @Test
    void toDateForANameIsRefused() {
        // given
        List<MappingRequest> rows =
                List.of(ID_ROW, new MappingRequest("name", LocalField.NAME, Transform.TO_DATE));

        // when
        InvalidMappingException error =
                assertThrows(InvalidMappingException.class, () -> service.save(2L, rows));

        // then
        assertEquals("to_date can only be used for joined_on", error.getMessage());
    }

    @Test
    void amountWithoutToNumberIsRefused() {
        // given
        List<MappingRequest> rows =
                List.of(ID_ROW, new MappingRequest("total", LocalField.AMOUNT, Transform.NONE));

        // when
        InvalidMappingException error =
                assertThrows(InvalidMappingException.class, () -> service.save(2L, rows));

        // then
        assertEquals("amount must use to_number", error.getMessage());
    }

    @Test
    void joinedOnWithoutToDateIsRefused() {
        // given
        List<MappingRequest> rows =
                List.of(ID_ROW, new MappingRequest("since", LocalField.JOINED_ON, Transform.NONE));

        // when
        InvalidMappingException error =
                assertThrows(InvalidMappingException.class, () -> service.save(2L, rows));

        // then
        assertEquals("joined_on must use to_date", error.getMessage());
    }

    @Test
    void toNumberForAmountAndToDateForJoinedOnAreSaved() {
        // given
        List<MappingRequest> rows = List.of(
                ID_ROW,
                new MappingRequest("total", LocalField.AMOUNT, Transform.TO_NUMBER),
                new MappingRequest("since", LocalField.JOINED_ON, Transform.TO_DATE));

        // when
        service.save(2L, rows);

        // then
        verify(mappings, times(3)).save(any());
    }
}
