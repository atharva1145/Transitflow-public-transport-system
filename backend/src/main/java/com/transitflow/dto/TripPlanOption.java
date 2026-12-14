package com.transitflow.dto;

import java.util.List;

public record TripPlanOption(
        String planType,
        int totalEstimatedMinutes,
        int totalDistanceMeters,
        int transferCount,
        String summary,
        List<TripLeg> legs
) {
    public record TripLeg(
            Long routeId,
            String routeCode,
            String routeName,
            String routeColor,
            Long fromStopId,
            String fromStopName,
            Long toStopId,
            String toStopName,
            int stopCount,
            int estimatedMinutes,
            int waitMinutes,
            double distanceMeters,
            String nextBusFleet,
            Integer nextBusEtaMinutes,
            String nextBusOccupancy
    ) {
    }
}
