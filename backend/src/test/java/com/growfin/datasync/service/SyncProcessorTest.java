package com.growfin.datasync.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.SyncRun;
import com.growfin.datasync.exception.PermanentPartnerException;
import com.growfin.datasync.exception.TemporaryPartnerException;
import com.growfin.datasync.mapping.FieldMapper;
import com.growfin.datasync.partner.PartnerClient;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.FieldMappingRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SyncProcessorTest {

    private static final int MAX_PAGES = 3;

    private final ConnectionRepository connections = mock(ConnectionRepository.class);
    private final FieldMappingRepository mappings = mock(FieldMappingRepository.class);
    private final PartnerClient partner = mock(PartnerClient.class);
    private final RecordWriter writer = mock(RecordWriter.class);
    private final RunFinisher finisher = mock(RunFinisher.class);
    private final Connection connection = new Connection();
    private final SyncRun run = mock(SyncRun.class);

    private final SyncProcessor processor = new SyncProcessor(
            connections, mappings, partner, new FieldMapper(), writer, finisher, MAX_PAGES);

    @BeforeEach
    void run418IsNew() {
        when(run.getId()).thenReturn(418L);
        when(run.getConnectionId()).thenReturn(2L);
        when(run.getJobSeq()).thenReturn(1);
        when(run.getLastPage()).thenReturn(0);
        when(connections.findById(2L)).thenReturn(Optional.of(connection));
        when(writer.savePage(any(), anyInt(), anyInt(), any())).thenReturn(true);
    }

    @Test
    void everyPageIsSavedUntilAPageIsEmpty() {
        // given: 2 pages, then an empty one
        when(partner.fetchPage(connection, 1)).thenReturn(page("Ravi"));
        when(partner.fetchPage(connection, 2)).thenReturn(page("Sam"));
        when(partner.fetchPage(connection, 3)).thenReturn(List.of());

        // when
        processor.process(run);

        // then
        verify(writer).savePage(any(), anyInt(), eq(1), any());
        verify(writer).savePage(any(), anyInt(), eq(2), any());
        verify(finisher).markDone(418L, 1);
    }

    @Test
    void retryContinuesAfterTheLastSavedPage() {
        // given: page 1 was saved before the failure
        when(run.getLastPage()).thenReturn(1);
        when(partner.fetchPage(connection, 2)).thenReturn(List.of());

        // when
        processor.process(run);

        // then
        verify(partner, never()).fetchPage(connection, 1);
        verify(partner).fetchPage(connection, 2);
    }

    @Test
    void stopsWhenAnotherWorkerHasTheRun() {
        // given
        when(partner.fetchPage(connection, 1)).thenReturn(page("Ravi"));
        when(writer.savePage(any(), anyInt(), anyInt(), any())).thenReturn(false);

        // when
        processor.process(run);

        // then
        verify(partner, never()).fetchPage(connection, 2);
        verifyNoInteractions(finisher);
    }

    @Test
    void partnerFailureDoesNotMarkTheRunDone() {
        // given
        when(partner.fetchPage(connection, 1)).thenThrow(new TemporaryPartnerException("The partner replied with 500"));

        // when, then
        assertThrows(TemporaryPartnerException.class, () -> processor.process(run));
        verifyNoInteractions(finisher);
    }

    @Test
    void samePageTwiceIsAnError() {
        // given: the partner ignores the page number
        when(partner.fetchPage(connection, 1)).thenReturn(page("Ravi"));
        when(partner.fetchPage(connection, 2)).thenReturn(page("Ravi"));

        // when, then
        assertThrows(PermanentPartnerException.class, () -> processor.process(run));
    }

    @Test
    void tooManyPagesIsAnError() {
        // given: 4 pages, but only 3 are allowed
        when(partner.fetchPage(connection, 1)).thenReturn(page("Ravi"));
        when(partner.fetchPage(connection, 2)).thenReturn(page("Sam"));
        when(partner.fetchPage(connection, 3)).thenReturn(page("Priya"));
        when(partner.fetchPage(connection, 4)).thenReturn(page("John"));

        // when, then
        assertThrows(PermanentPartnerException.class, () -> processor.process(run));
    }

    /** A page with one record. */
    private static List<JsonNode> page(String name) {
        JsonNode record = new ObjectMapper().createObjectNode().put("name", name);
        return List.of(record);
    }
}
