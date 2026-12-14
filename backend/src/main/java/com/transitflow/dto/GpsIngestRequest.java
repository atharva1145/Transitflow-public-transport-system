package com.transitflow.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record GpsIngestRequest(
        Long vehicleId,
        String fleetNumber,
        Long routeId,
        @NotNull @Min(-90) @Max(90) Double latitude,
        @NotNull @Min(-180) @Max(180) Double longitude,
        Double speedKmh,
        Double heading,
        Integer occupancyPercent,
        Integer passengerCount,
        Instant timestamp
) {
}
