package com.transitflow.domain;

public enum OccupancyLevel {
    LOW,
    MEDIUM,
    HIGH,
    OVERCROWDED;

    public static OccupancyLevel fromPercent(int percent) {
        if (percent >= 85) {
            return OVERCROWDED;
        }
        if (percent >= 65) {
            return HIGH;
        }
        if (percent >= 35) {
            return MEDIUM;
        }
        return LOW;
    }
}
