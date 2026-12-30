package com.growfin.datasync.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.Transform;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class FieldMapperTest {

    private final FieldMapper mapper = new FieldMapper();

    @Test
    void valueIsCopiedToOurField() throws Exception {
        // given
        JsonNode record = json("{\"full_name\":\"Ravi\"}");
        FieldMapping mapping = mapping("full_name", LocalField.NAME, Transform.NONE);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals("Ravi", mapped.name());
        assertTrue(mapped.errors().isEmpty());
    }

    @Test
    void valueInsideAnotherObjectIsFound() throws Exception {
        // given
        JsonNode record = json("{\"address\":{\"city\":\"Madurai\"}}");
        FieldMapping mapping = mapping("address.city", LocalField.CITY, Transform.NONE);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals("Madurai", mapped.city());
    }

    @Test
    void numberIdBecomesText() throws Exception {
        // given
        JsonNode record = json("{\"id\":101}");
        FieldMapping mapping = mapping("id", LocalField.EXTERNAL_ID, Transform.NONE);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals("101", mapped.externalId());
    }

    @Test
    void trimRemovesSpaces() throws Exception {
        // given
        JsonNode record = json("{\"company\":\"  Growfin  \"}");
        FieldMapping mapping = mapping("company", LocalField.COMPANY, Transform.TRIM);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals("Growfin", mapped.company());
    }

    @Test
    void lowerMakesSmallLetters() throws Exception {
        // given
        JsonNode record = json("{\"email\":\"RAVI@Gmail.com\"}");
        FieldMapping mapping = mapping("email", LocalField.EMAIL, Transform.LOWER);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals("ravi@gmail.com", mapped.email());
    }

    @Test
    void textBecomesANumber() throws Exception {
        // given
        JsonNode record = json("{\"total\":\"250.5\"}");
        FieldMapping mapping = mapping("total", LocalField.AMOUNT, Transform.TO_NUMBER);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals(new BigDecimal("250.5000"), mapped.amount());
    }

    @Test
    void longNumberIsRoundedTo4Digits() throws Exception {
        // given
        JsonNode record = json("{\"total\":\"1.23456\"}");
        FieldMapping mapping = mapping("total", LocalField.AMOUNT, Transform.TO_NUMBER);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals(new BigDecimal("1.2346"), mapped.amount());
    }

    @Test
    void textBecomesADate() throws Exception {
        // given
        JsonNode record = json("{\"since\":\"2026-12-29\"}");
        FieldMapping mapping = mapping("since", LocalField.JOINED_ON, Transform.TO_DATE);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals(LocalDate.of(2026, 12, 29), mapped.joinedOn());
    }

    @Test
    void wrongNumberIsAnErrorButOtherFieldsStillWork() throws Exception {
        // given
        JsonNode record = json("{\"id\":7,\"total\":\"abc\"}");
        List<FieldMapping> mappings = List.of(
                mapping("total", LocalField.AMOUNT, Transform.TO_NUMBER),
                mapping("id", LocalField.EXTERNAL_ID, Transform.NONE));

        // when
        MappedRecord mapped = mapper.map(record, mappings);

        // then
        assertEquals(List.of("amount is not a number"), mapped.errors());
        assertEquals("7", mapped.externalId());
    }

    @Test
    void numberWithMoreThan15DigitsIsAnError() throws Exception {
        // given: 16 digits
        JsonNode record = json("{\"total\":\"1234567890123456\"}");
        FieldMapping mapping = mapping("total", LocalField.AMOUNT, Transform.TO_NUMBER);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals(List.of("amount is too big"), mapped.errors());
    }

    @Test
    void numberWith15DigitsIsFine() throws Exception {
        // given
        JsonNode record = json("{\"total\":\"123456789012345\"}");
        FieldMapping mapping = mapping("total", LocalField.AMOUNT, Transform.TO_NUMBER);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertTrue(mapped.errors().isEmpty());
    }

    @Test
    void wrongDateIsAnError() throws Exception {
        // given
        JsonNode record = json("{\"since\":\"29/12/2026\"}");
        FieldMapping mapping = mapping("since", LocalField.JOINED_ON, Transform.TO_DATE);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals(List.of("joined_on is not a date like 2026-12-31"), mapped.errors());
    }

    @Test
    void missingIdIsAnError() throws Exception {
        // given
        JsonNode record = json("{\"name\":\"Ravi\"}");
        FieldMapping mapping = mapping("id", LocalField.EXTERNAL_ID, Transform.NONE);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals(List.of("external_id is missing"), mapped.errors());
    }

    @Test
    void otherMissingFieldIsJustEmpty() throws Exception {
        // given
        JsonNode record = json("{\"total\":null}");
        List<FieldMapping> mappings = List.of(
                mapping("total", LocalField.AMOUNT, Transform.TO_NUMBER),
                mapping("address.city", LocalField.CITY, Transform.TRIM));

        // when
        MappedRecord mapped = mapper.map(record, mappings);

        // then
        assertNull(mapped.amount());
        assertNull(mapped.city());
        assertTrue(mapped.errors().isEmpty());
    }

    @Test
    void groupOfValuesIsAnError() throws Exception {
        // given: address is a group, address.city would be one value
        JsonNode record = json("{\"address\":{\"city\":\"Madurai\"}}");
        FieldMapping mapping = mapping("address", LocalField.CITY, Transform.NONE);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals(List.of("city is a group of values, not one value"), mapped.errors());
    }

    @Test
    void textOf256LettersIsAnError() throws Exception {
        // given
        JsonNode record = json("{\"name\":\"" + "x".repeat(256) + "\"}");
        FieldMapping mapping = mapping("name", LocalField.NAME, Transform.NONE);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals(List.of("name is longer than 255 characters"), mapped.errors());
    }

    @Test
    void idOf192LettersIsAnError() throws Exception {
        // given
        JsonNode record = json("{\"id\":\"" + "x".repeat(192) + "\"}");
        FieldMapping mapping = mapping("id", LocalField.EXTERNAL_ID, Transform.NONE);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals(List.of("external_id is longer than 191 characters"), mapped.errors());
    }

    @Test
    void spacesAroundTheIdAreRemoved() throws Exception {
        // given
        JsonNode record = json("{\"id\":\"E12 \"}");
        FieldMapping mapping = mapping("id", LocalField.EXTERNAL_ID, Transform.NONE);

        // when
        MappedRecord mapped = mapper.map(record, List.of(mapping));

        // then
        assertEquals("E12", mapped.externalId());
    }

    private static JsonNode json(String text) throws Exception {
        return new ObjectMapper().readTree(text);
    }

    private static FieldMapping mapping(String externalField, LocalField localField, Transform transform) {
        return new FieldMapping(2L, externalField, localField, transform);
    }
}
