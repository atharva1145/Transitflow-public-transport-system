package com.transitflow.dto;

import java.util.List;

public record RouteAnalyticsDto(
        Long routeId,
        String routeCode,
        String routeName,
        String colorHex,
        double onTimePerformancePercent,
        double averageDelaySeconds,
        double averageSpeedKmh,
        double headwayRegularityPercent,
        double averageOccupancyPercent,
        int activeBuses,
        int activeDisruptions,
        long totalHistoricalSamples,
        List<HourlyPatternPoint> hourlyPattern
) {
}
