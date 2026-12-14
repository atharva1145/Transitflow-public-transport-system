package com.transitflow.dto;

import java.util.List;

public record RouteStopDto(
        Long stopId,
        String stopCode,
        String stopName,
        String area,
        double latitude,
        double longitude,
        int sequenceOrder,
        double distanceFromStartMeters,
        int scheduledMinutesFromStart
) {
}
