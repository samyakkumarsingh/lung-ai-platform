package com.example.lungbackend;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.lungbackend.prediction.dto.PredictionResponse;
import com.example.lungbackend.security.AuthenticatedUserPrincipal;

@RestController
@RequestMapping("/api")
public class PredictionController {

    private final PredictionService predictionService;

    public PredictionController(PredictionService predictionService) {
        this.predictionService = predictionService;
    }

    @PostMapping(value = "/predict", produces = "application/json")
    public ResponseEntity<PredictionResponse> predict(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal AuthenticatedUserPrincipal user
    ) {
        // user may be null in dev-bypass mode — PredictionService handles both cases
        String userId = user != null ? user.userId() : null;
        return ResponseEntity.ok(predictionService.callAI(userId, file));
    }
}
