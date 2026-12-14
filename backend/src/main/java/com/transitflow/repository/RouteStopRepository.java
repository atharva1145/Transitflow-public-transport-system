package com.transitflow.repository;

import com.transitflow.domain.RouteStop;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RouteStopRepository extends JpaRepository<RouteStop, Long> {
    List<RouteStop> findByRouteIdOrderBySequenceOrderAsc(Long routeId);
    List<RouteStop> findByStopId(Long stopId);
    void deleteByRouteId(Long routeId);
}
