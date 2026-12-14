package com.transitflow.dto;

import java.util.List;

public record SystemOverviewDto(
        int totalRoutes,
        int totalStops,
        int totalBuses,
        int activeBuses,
        int delayedBuses,
        int overcrowdedBuses,
        int activeDisruptions,
        long historicalSamplesCount,
        double networkOtpPercent,
        double avgNetworkSpeedKmh,
        boolean simulatorRunning,
        double simulatorSpeedMultiplier,
        List<RouteAnalyticsDto> routeAnalytics,
        List<HourlyPatternPoint> networkHourlyPattern
) {
}
