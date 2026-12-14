package com.transitflow.repository;

import com.transitflow.domain.TelemetrySample;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TelemetrySampleRepository extends JpaRepository<TelemetrySample, Long> {
    List<TelemetrySample> findTop50ByVehicleIdOrderByRecordedAtDesc(Long vehicleId);
}
