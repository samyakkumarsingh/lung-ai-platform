package com.example.lungbackend.scan.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.lungbackend.scan.entity.ScanRecord;

public interface ScanRecordRepository extends JpaRepository<ScanRecord, String> {

    List<ScanRecord> findAllByOrderByCreatedAtDesc();

    List<ScanRecord> findByUser_IdOrderByCreatedAtDesc(String userId);
}
