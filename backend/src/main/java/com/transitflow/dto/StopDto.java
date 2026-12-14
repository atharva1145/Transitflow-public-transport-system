package com.transitflow.dto;

import java.util.List;

public record StopDto(
        Long id,
        String stopCode,
        String name,
        String area,
        double latitude,
        double longitude,
        boolean shelter,
        boolean wheelchairAccessible,
        Double distanceMeters
) {
}
