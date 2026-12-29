package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.growfin.datasync.dto.response.PreviewResponse;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.exception.TemporaryPartnerException;
import com.growfin.datasync.mapping.FieldMapper;
import com.growfin.datasync.partner.PartnerClient;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The good cases are in PreviewControllerTest. */
class PreviewServiceTest {

    private final ConnectionRepository connections = mock(ConnectionRepository.class);
    private final PartnerClient partnerClient = mock(PartnerClient.class);
    private final PreviewService service = new PreviewService(
            connections, mock(FieldMappingRepository.class), mock(MappingService.class),
            partnerClient, new FieldMapper());

    private final Connection connection = new Connection();

    @BeforeEach
    void connection2Exists() {
        when(connections.findById(2L)).thenReturn(Optional.of(connection));
    }

    @Test
    void partnerWithoutRecordsGivesAnEmptyPreview() {
        // given
        when(partnerClient.fetchPage(connection, 1)).thenReturn(List.of());

        // when
        PreviewResponse preview = service.previewSaved(2L);

        // then
        assertNull(preview.original());
        assertNull(preview.mapped());
    }

    @Test
    void partnerErrorIsPassedOn() {
        // given
        when(partnerClient.fetchPage(connection, 1)).thenThrow(new TemporaryPartnerException("down"));

        // when, then: GlobalExceptionHandler turns it into a 502
        assertThrows(TemporaryPartnerException.class, () -> service.previewSaved(2L));
    }
}
