ALTER TABLE scans
    ADD COLUMN prediction_label VARCHAR(120) NULL,
    ADD COLUMN confidence_score DECIMAL(6,5) NULL,
    ADD COLUMN heatmap_reference LONGTEXT NULL;
