package com.transitflow.repository;

import com.transitflow.domain.DisruptionEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DisruptionEventRepository extends JpaRepository<DisruptionEvent, Long> {
    List<DisruptionEvent> findByActiveTrueOrderByCreatedAtDesc();
    List<DisruptionEvent> findAllByOrderByCreatedAtDesc();
    List<DisruptionEvent> findByRouteIdAndActiveTrue(Long routeId);
}
