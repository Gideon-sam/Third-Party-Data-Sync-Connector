package com.growfin.datasync.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.growfin.datasync.TestContainersConfig;
import com.growfin.datasync.entity.Connection;
import com.growfin.datasync.entity.SyncedRecord;
import com.growfin.datasync.repository.ConnectionRepository;
import com.growfin.datasync.repository.SyncedRecordRepository;
import com.growfin.datasync.service.JwtService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

/** Tests Export CSV with a real MySQL. */
@SpringBootTest(properties = "partner.allowed-hosts=partner.com")
@AutoConfigureMockMvc
@Import(TestContainersConfig.class)
class RecordControllerTest {

    private static final String HEADER = "external_id,name,email,city,company,amount,joined_on\n";

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwtService;
    @Autowired private ConnectionRepository connections;
    @Autowired private SyncedRecordRepository records;

    private Long connectionId;

    @BeforeEach
    void startWithOneConnection() {
        connections.deleteAll();
        connectionId = saveConnection("Ravi Shop");
    }

    @Test
    void exportGivesAllFieldsOfARecord() throws Exception {
        // given
        SyncedRecord ravi = record(connectionId, "C1", "Ravi");
        ravi.setEmail("ravi@gmail.com");
        ravi.setCity("Chennai");
        ravi.setCompany("Ravi Shop");
        ravi.setAmount(new BigDecimal("-500"));
        ravi.setJoinedOn(LocalDate.parse("2026-12-30"));
        records.save(ravi);

        // when
        MockHttpServletResponse response = export(connectionId);

        // then
        assertEquals(200, response.getStatus());
        assertEquals("text/csv;charset=UTF-8", response.getContentType());
        assertEquals(HEADER
                + "\"C1\",\"Ravi\",\"ravi@gmail.com\",\"Chennai\",\"Ravi Shop\",-500.0000,2026-12-30\n",
                response.getContentAsString());
    }

    @Test
    void emptyFieldsStayEmpty() throws Exception {
        // given
        records.save(record(connectionId, "C1", null));

        // when
        String csv = export(connectionId).getContentAsString();

        // then
        assertEquals(HEADER + "\"C1\",,,,,,\n", csv);
    }

    @Test
    void commaAndQuotesStayInOneCell() throws Exception {
        // given
        records.save(record(connectionId, "C1", "Ravi \"RK\", Chennai"));

        // when
        String csv = export(connectionId).getContentAsString();

        // then
        assertEquals(HEADER + "\"C1\",\"Ravi \"\"RK\"\", Chennai\",,,,,\n", csv);
    }

    @Test
    void formulasAreNotRunByExcel() throws Exception {
        // given
        records.save(record(connectionId, "C1", "=1+1"));
        records.save(record(connectionId, "C2", "+1"));
        records.save(record(connectionId, "C3", "-1"));
        records.save(record(connectionId, "C4", "@A1"));

        // when
        String csv = export(connectionId).getContentAsString();

        // then
        assertEquals(HEADER
                + "\"C1\",\"'=1+1\",,,,,\n"
                + "\"C2\",\"'+1\",,,,,\n"
                + "\"C3\",\"'-1\",,,,,\n"
                + "\"C4\",\"'@A1\",,,,,\n", csv);
    }

    @Test
    void recordsOfOtherConnectionsAreNotInTheFile() throws Exception {
        // given
        Long otherId = saveConnection("Priya Shop");
        records.save(record(otherId, "C9", "Priya"));

        // when
        String csv = export(connectionId).getContentAsString();

        // then
        assertEquals(HEADER, csv);
    }

    @Test
    void unknownConnectionGives404() throws Exception {
        // given
        Long unknownId = 999999L;

        // when
        MockHttpServletResponse response = export(unknownId);

        // then
        assertEquals(404, response.getStatus());
    }

    @Test
    void noTokenGives401() throws Exception {
        // given
        String url = "/api/connections/" + connectionId + "/records.csv";

        // when
        MockHttpServletResponse response = mvc.perform(get(url)).andReturn().getResponse();

        // then
        assertEquals(401, response.getStatus());
    }

    private MockHttpServletResponse export(Long id) throws Exception {
        String token = jwtService.createToken("ravi");
        return mvc.perform(get("/api/connections/" + id + "/records.csv")
                .header("Authorization", "Bearer " + token)).andReturn().getResponse();
    }

    private SyncedRecord record(Long connection, String externalId, String name) {
        SyncedRecord record = new SyncedRecord(connection, externalId);
        record.setName(name);
        record.setUpdatedAt(Instant.parse("2026-12-30T10:00:00Z"));
        return record;
    }

    private Long saveConnection(String name) {
        Connection connection = new Connection();
        connection.setName(name);
        connection.setBaseUrl("https://partner.com");
        connection.setResourcePath("/users");
        connection.setExternalKeyField("id");
        connection.setIntervalMinutes(60);
        return connections.save(connection).getId();
    }
}
