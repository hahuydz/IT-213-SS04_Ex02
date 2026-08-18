package com.example.incident.dto;

/**
 * DTO immutable dùng làm biên tin cậy (trust boundary) cho dữ liệu do LLM bóc tách.
 * Các giá trị trong record này vẫn được xem là dữ liệu chưa tin cậy và phải được
 * kiểm tra trước khi chuyển thành JPA Entity.
 */
public record IncidentExtraction(
        String incidentType,
        String severity,
        String location,
        String description,
        String occurredAt
) {
}
