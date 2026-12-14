package com.transitflow.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record StopCreateRequest(
        @NotBlank String stopCode,
        @NotBlank String name,
        String area,
        @NotNull Double latitude,
        @NotNull Double longitude,
        Boolean shelter,
        Boolean wheelchairAccessible
) {
}
