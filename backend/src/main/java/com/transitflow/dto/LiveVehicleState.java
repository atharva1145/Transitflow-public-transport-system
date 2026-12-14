package com.transitflow.dto;

import com.transitflow.domain.OccupancyLevel;
import com.transitflow.domain.VehicleStatus;

import java.time.Instant;

public record LiveVehicleState(
        Long vehicleId,
        String fleetNumber,
        String registrationNumber,
        Long routeId,
        String routeCode,
        String routeName,
        String routeColor,
        String depot,
        double latitude,
        double longitude,
        double speedKmh,
        double heading,
        int occupancyPercent,
        int passengerCount,
        int capacity,
        OccupancyLevel occupancyLevel,
        VehicleStatus status,
        boolean acBus,
        boolean electric,
        int currentStopSequence,
        Long nextStopId,
        String nextStopName,
        int etaToNextStopSeconds,
        int delaySeconds,
        double routeProgressRatio,
        boolean directionForward,
        Instant timestamp
) {
}
