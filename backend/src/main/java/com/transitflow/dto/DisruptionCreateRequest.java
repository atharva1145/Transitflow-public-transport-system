package com.transitflow.dto;

import com.transitflow.domain.DisruptionSeverity;
import com.transitflow.domain.DisruptionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record DisruptionCreateRequest(
        Long routeId,
        Long stopId,
        Long vehicleId,
        @NotNull DisruptionType type,
        @NotNull DisruptionSeverity severity,
        @NotBlank String title,
        String description,
        Integer delayPenaltySeconds,
        String reportedBy
) {
}
