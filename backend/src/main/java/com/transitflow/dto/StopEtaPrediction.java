package com.transitflow.dto;

import com.transitflow.domain.OccupancyLevel;

import java.time.Instant;

public record StopEtaPrediction(
        Long vehicleId,
        String fleetNumber,
        String registrationNumber,
        Long routeId,
        String routeCode,
        String routeName,
        String routeColor,
        Long stopId,
        String stopName,
        int predictedArrivalSeconds,
        int minArrivalSeconds,
        int maxArrivalSeconds,
        int scheduledArrivalSeconds,
        int delaySeconds,
        double distanceRemainingMeters,
        int historicalPatternSeconds,
        int liveSpeedSeconds,
        int dwellSeconds,
        int disruptionPenaltySeconds,
        double confidenceScore,
        String predictionBasis,
        OccupancyLevel occupancyLevel,
        int occupancyPercent,
        double currentSpeedKmh,
        boolean acBus,
        boolean electric,
        Instant predictedArrivalTime
) {
}
