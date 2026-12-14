package com.transitflow.dto;

public record HourlyPatternPoint(
        int hourOfDay,
        String label,
        double avgDelaySeconds,
        double avgSpeedKmh,
        long sampleCount
) {
}
