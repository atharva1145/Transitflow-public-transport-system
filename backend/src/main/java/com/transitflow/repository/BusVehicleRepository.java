package com.transitflow.repository;

import com.transitflow.domain.BusVehicle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BusVehicleRepository extends JpaRepository<BusVehicle, Long> {
    Optional<BusVehicle> findByFleetNumber(String fleetNumber);
    Optional<BusVehicle> findByRegistrationNumber(String registrationNumber);
    List<BusVehicle> findByAssignedRouteId(Long routeId);
}
