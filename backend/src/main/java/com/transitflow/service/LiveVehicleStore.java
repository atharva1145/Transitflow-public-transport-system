package com.transitflow.service;

import com.transitflow.dto.LiveVehicleState;

import java.util.List;
import java.util.Optional;

public interface LiveVehicleStore {
    void save(LiveVehicleState state);
    Optional<LiveVehicleState> findByVehicleId(Long vehicleId);
    List<LiveVehicleState> findAll();
    List<LiveVehicleState> findByRouteId(Long routeId);
}
