package com.transitflow.dto;

import jakarta.validation.constraints.NotBlank;

public record SubscriptionCreateRequest(
        @NotBlank String passengerName,
        String channel,
        Long routeId,
        Long stopId,
        Integer notifyMinutesBefore,
        Boolean notifyOnDelay,
        Boolean notifyOnOvercrowding
) {
}
