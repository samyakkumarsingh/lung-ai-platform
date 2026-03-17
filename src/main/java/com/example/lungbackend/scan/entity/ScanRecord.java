package com.example.lungbackend.scan.entity;

import java.math.BigDecimal;

import com.example.lungbackend.auth.entity.User;
import com.example.lungbackend.common.persistence.AuditableEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "scans")
public class ScanRecord extends AuditableEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 255)
    private String filename;

    @Column(name = "result_json", nullable = false, columnDefinition = "LONGTEXT")
    private String resultJson;

    @Column(name = "prediction_label", length = 120)
    private String predictionLabel;

    @Column(name = "confidence_score", precision = 6, scale = 5)
    private BigDecimal confidenceScore;

    @Column(name = "heatmap_reference", columnDefinition = "LONGTEXT")
    private String heatmapReference;

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getFilename() {
        return filename;
    }

    public void setFilename(String filename) {
        this.filename = filename;
    }

    public String getResultJson() {
        return resultJson;
    }

    public void setResultJson(String resultJson) {
        this.resultJson = resultJson;
    }

    public String getPredictionLabel() {
        return predictionLabel;
    }

    public void setPredictionLabel(String predictionLabel) {
        this.predictionLabel = predictionLabel;
    }

    public BigDecimal getConfidenceScore() {
        return confidenceScore;
    }

    public void setConfidenceScore(BigDecimal confidenceScore) {
        this.confidenceScore = confidenceScore;
    }

    public String getHeatmapReference() {
        return heatmapReference;
    }

    public void setHeatmapReference(String heatmapReference) {
        this.heatmapReference = heatmapReference;
    }
}
