package com.transitflow.dto;

import java.util.List;

public record RouteDto(
        Long id,
        String routeCode,
        String name,
        String origin,
        String destination,
        String colorHex,
        int headwayMinutes,
        double avgScheduledSpeedKmh,
        boolean active,
        List<double[]> polyline,
        List<RouteStopDto> stops,
        int activeVehicleCount
) {
}
