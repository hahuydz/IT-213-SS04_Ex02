package com.example.incident.mapper;

import com.example.incident.domain.IncidentReport;
import com.example.incident.domain.IncidentSeverity;
import com.example.incident.domain.IncidentType;
import com.example.incident.dto.IncidentExtraction;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;

@Component
public class IncidentReportMapper {

    private static final int MAX_LOCATION_LENGTH = 255;
    private static final int MAX_DESCRIPTION_LENGTH = 2000;

    public IncidentReport toEntity(IncidentExtraction extraction, String rawMessage) {
        if (extraction == null) {
            throw new IllegalArgumentException("IncidentExtraction must not be null");
        }

        IncidentType incidentType = parseEnum(
                IncidentType.class,
                requireText(extraction.incidentType(), "incidentType", 40),
                "incidentType"
        );

        IncidentSeverity severity = parseEnum(
                IncidentSeverity.class,
                requireText(extraction.severity(), "severity", 20),
                "severity"
        );

        String location = requireText(extraction.location(), "location", MAX_LOCATION_LENGTH);
        String description = requireText(extraction.description(), "description", MAX_DESCRIPTION_LENGTH);
        LocalDateTime occurredAt = parseDateTime(extraction.occurredAt());
        String safeRawMessage = requireText(rawMessage, "rawMessage", 10_000);

        return new IncidentReport(
                incidentType,
                severity,
                location,
                description,
                occurredAt,
                safeRawMessage
        );
    }

    private String requireText(String value, String fieldName, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be null or blank");
        }

        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new IllegalArgumentException(fieldName + " exceeds max length " + maxLength);
        }

        return normalized;
    }

    private LocalDateTime parseDateTime(String value) {
        String normalized = requireText(value, "occurredAt", 40);
        try {
            return LocalDateTime.parse(normalized);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(
                    "occurredAt must use ISO-8601 format, for example 2026-08-18T03:15:00",
                    ex
            );
        }
    }

    private <E extends Enum<E>> E parseEnum(Class<E> enumClass, String value, String fieldName) {
        String normalized = value
                .trim()
                .toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');

        try {
            return Enum.valueOf(enumClass, normalized);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    fieldName + " contains unsupported value: " + value,
                    ex
            );
        }
    }
}
