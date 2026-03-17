package com.example.lungbackend.scan.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.lungbackend.scan.dto.ScanHistoryResponse;
import com.example.lungbackend.scan.service.ScanQueryService;
import com.example.lungbackend.security.AuthenticatedUserPrincipal;

@RestController
@RequestMapping("/api/scans")
public class ScanController {

    private final ScanQueryService scanQueryService;

    public ScanController(ScanQueryService scanQueryService) {
        this.scanQueryService = scanQueryService;
    }

    @GetMapping
    public ResponseEntity<List<ScanHistoryResponse>> getScans(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        if (principal == null) {
            // Dev bypass mode — return empty list
            return ResponseEntity.ok(List.of());
        }
        return ResponseEntity.ok(scanQueryService.getScansForUser(principal));
    }
}
