package com.example.lungbackend.scan.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.lungbackend.scan.dto.ScanHistoryResponse;
import com.example.lungbackend.scan.entity.ScanRecord;
import com.example.lungbackend.scan.repository.ScanRecordRepository;
import com.example.lungbackend.security.AuthenticatedUserPrincipal;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class ScanQueryService {

    private final ScanRecordRepository scanRecordRepository;
    private final ObjectMapper objectMapper;

    public ScanQueryService(ScanRecordRepository scanRecordRepository, ObjectMapper objectMapper) {
        this.scanRecordRepository = scanRecordRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<ScanHistoryResponse> getScansForUser(AuthenticatedUserPrincipal principal) {
        List<ScanRecord> records = switch (principal.role()) {
            case DOCTOR -> scanRecordRepository.findAllByOrderByCreatedAtDesc();
            case PATIENT -> scanRecordRepository.findByUser_IdOrderByCreatedAtDesc(principal.userId());
        };

        return records.stream()
                .map(this::mapRecord)
                .toList();
    }

    private ScanHistoryResponse mapRecord(ScanRecord record) {
        JsonNode result = readJson(record.getResultJson());
        return new ScanHistoryResponse(
                record.getId(),
                record.getUser().getId(),
                record.getUser().getName(),
                record.getFilename(),
                record.getPredictionLabel(),
                record.getConfidenceScore(),
                record.getHeatmapReference(),
                result,
                record.getCreatedAt()
        );
    }

    private JsonNode readJson(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception exception) {
            return objectMapper.createObjectNode().put("raw", json);
        }
    }
}
