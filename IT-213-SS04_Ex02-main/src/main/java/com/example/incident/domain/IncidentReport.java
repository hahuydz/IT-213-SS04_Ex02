package com.example.incident.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "incident_reports")
public class IncidentReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "incident_type", nullable = false, length = 40)
    private IncidentType incidentType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private IncidentSeverity severity;

    @Column(nullable = false, length = 255)
    private String location;

    @Column(nullable = false, length = 2000)
    private String description;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @Lob
    @Column(name = "raw_message", nullable = false)
    private String rawMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * JPA/Hibernate cần no-arg constructor. Để protected nhằm không khuyến khích
     * code nghiệp vụ tạo Entity ở trạng thái rỗng/không hợp lệ.
     */
    protected IncidentReport() {
    }

    public IncidentReport(
            IncidentType incidentType,
            IncidentSeverity severity,
            String location,
            String description,
            LocalDateTime occurredAt,
            String rawMessage
    ) {
        this.incidentType = incidentType;
        this.severity = severity;
        this.location = location;
        this.description = description;
        this.occurredAt = occurredAt;
        this.rawMessage = rawMessage;
    }

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public IncidentType getIncidentType() {
        return incidentType;
    }

    public IncidentSeverity getSeverity() {
        return severity;
    }

    public String getLocation() {
        return location;
    }

    public String getDescription() {
        return description;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public String getRawMessage() {
        return rawMessage;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
