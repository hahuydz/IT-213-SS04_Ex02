package com.example.incident.runner;

import com.example.incident.domain.IncidentReport;
import com.example.incident.dto.IncidentExtraction;
import com.example.incident.mapper.IncidentReportMapper;
import com.example.incident.repository.IncidentReportRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class RuntimeVerificationRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(RuntimeVerificationRunner.class);

    private final IncidentReportMapper mapper;
    private final IncidentReportRepository repository;

    public RuntimeVerificationRunner(
            IncidentReportMapper mapper,
            IncidentReportRepository repository
    ) {
        this.mapper = mapper;
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        log.info("========== RUNTIME VERIFICATION START ==========");

        IncidentExtraction extraction = new IncidentExtraction(
                "VEHICLE_BREAKDOWN",
                "HIGH",
                "Km 42 - QL1A",
                "Truck engine stopped and the driver cannot continue the route.",
                "2026-08-18T03:15:00"
        );

        log.info("IncidentExtraction record created successfully: {}", extraction);

        IncidentReport report = mapper.toEntity(
                extraction,
                "Xe bị chết máy tại Km 42 QL1A, hiện không thể tiếp tục hành trình."
        );

        log.info(
                "Mapping DTO -> Entity successful: type={}, severity={}, location={}",
                report.getIncidentType(),
                report.getSeverity(),
                report.getLocation()
        );

        IncidentReport saved = repository.saveAndFlush(report);

        log.info("IncidentReport persisted successfully with generated id={}", saved.getId());
        log.info("Hibernate/JPA Entity initialization completed without runtime error.");
        log.info("========== RUNTIME VERIFICATION PASSED ==========");
    }
}
