package com.growfin.datasync.mapping;

import com.fasterxml.jackson.databind.JsonNode;
import com.growfin.datasync.entity.FieldMapping;
import com.growfin.datasync.entity.enums.LocalField;
import com.growfin.datasync.entity.enums.Transform;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Turns one partner record into our fields, using the saved mappings. */
@Component
public class FieldMapper {

    // The sizes of our MySQL columns
    private static final int MAX_ID_LENGTH = 191;
    private static final int MAX_TEXT_LENGTH = 255;
    private static final int MAX_DIGITS_BEFORE_POINT = 15;
    private static final int DIGITS_AFTER_POINT = 4;

    /** A bad value becomes an error text in the result. It never stops the sync. */
    public MappedRecord map(JsonNode partnerRecord, List<FieldMapping> mappings) {
        Map<LocalField, Object> values = new EnumMap<>(LocalField.class);
        List<String> errors = new ArrayList<>();

        for (FieldMapping mapping : mappings) {
            // EXTERNAL_ID, NAME, EMAIL, AMOUNT
            LocalField field = mapping.getLocalField();
            try {
                String text = readText(partnerRecord, mapping.getExternalField());
                if (field == LocalField.EXTERNAL_ID && text != null) {
                    text = text.strip(); // MySQL sees "E12" and "E12 " as the same ID
                }
                Object value = applyTransform(text, mapping.getTransform());
                checkValue(field, value);
                values.put(field, value);
            } catch (IllegalArgumentException e) {
                errors.add(field.name().toLowerCase() + " " + e.getMessage());
            }
        }

        return new MappedRecord(
                (String) values.get(LocalField.EXTERNAL_ID),
                (String) values.get(LocalField.NAME),
                (String) values.get(LocalField.EMAIL),
                (String) values.get(LocalField.CITY),
                (String) values.get(LocalField.COMPANY),
                (BigDecimal) values.get(LocalField.AMOUNT),
                (LocalDate) values.get(LocalField.JOINED_ON),
                errors);
    }

    /**
     * "address.city" means: open address, then take city. Gives null if it is not
     * there.
     */
    private String readText(JsonNode partnerRecord, String path) {
        JsonNode node = partnerRecord;
        for (String part : path.split("\\.")) {
            node = node.path(part);
        }
        if (node.isContainerNode()) {
            throw new IllegalArgumentException("is a group of values, not one value");
        }
        if (node.isMissingNode() || node.isNull() || node.asText().isBlank()) {
            return null;
        }
        return node.asText();
    }

    // " SAM " - > (TRIM) - > "SAM"
    private Object applyTransform(String text, Transform transform) {
        if (text == null) {
            return null;
        }
        return switch (transform) {
            case NONE -> text;
            case TRIM -> text.strip();
            case LOWER -> text.toLowerCase();
            case TO_NUMBER -> toNumber(text);
            case TO_DATE -> toDate(text);
        };
    }

    private BigDecimal toNumber(String text) {
        BigDecimal number;
        try {
            number = new BigDecimal(text.strip());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("is not a number");
        }
        if (number.precision() - number.scale() > MAX_DIGITS_BEFORE_POINT) {
            throw new IllegalArgumentException("is too big");
        }
        // Round like MySQL does, or the next sync would see a difference
        return number.setScale(DIGITS_AFTER_POINT, RoundingMode.HALF_UP);
    }

    private LocalDate toDate(String text) {
        try {
            return LocalDate.parse(text.strip());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("is not a date like 2026-12-31");
        }
    }

    private void checkValue(LocalField field, Object value) {
        if (field == LocalField.EXTERNAL_ID && value == null) {
            throw new IllegalArgumentException("is missing");
        }

        int maxLength;

        if (field == LocalField.EXTERNAL_ID) {
            maxLength = MAX_ID_LENGTH;
        } else {
            maxLength = MAX_TEXT_LENGTH;
        }

        if (value instanceof String text && text.length() > maxLength) {
            throw new IllegalArgumentException("is longer than " + maxLength + " characters");
        }
    }
}
