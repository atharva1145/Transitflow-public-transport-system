package com.transitflow.repository;

import com.transitflow.domain.TransitStop;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TransitStopRepository extends JpaRepository<TransitStop, Long> {
    Optional<TransitStop> findByStopCode(String stopCode);
    List<TransitStop> findByNameContainingIgnoreCaseOrAreaContainingIgnoreCase(String name, String area);
}
