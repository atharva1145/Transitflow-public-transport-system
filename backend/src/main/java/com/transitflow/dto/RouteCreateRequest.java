package com.transitflow.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

public record RouteCreateRequest(
        @NotBlank String routeCode,
        @NotBlank String name,
        String origin,
        String destination,
        String colorHex,
        Integer headwayMinutes,
        Double avgScheduledSpeedKmh,
        List<Long> stopIds,
        List<double[]> polyline
) {
}
