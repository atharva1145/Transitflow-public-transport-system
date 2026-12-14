package com.transitflow.dto;

import jakarta.validation.constraints.NotBlank;

public record BusCreateRequest(
        @NotBlank String fleetNumber,
        @NotBlank String registrationNumber,
        String depot,
        Integer capacity,
        Boolean acBus,
        Boolean electric,
        Long assignedRouteId
) {
}
