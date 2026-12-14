package com.transitflow.service;

import com.transitflow.config.TransitFlowProperties;
import com.transitflow.domain.DisruptionEvent;
import com.transitflow.domain.DisruptionSeverity;
import com.transitflow.domain.DisruptionType;
import com.transitflow.domain.VehicleStatus;
import com.transitflow.dto.DisruptionCreateRequest;
import com.transitflow.dto.LiveVehicleState;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class DelayMonitorWorker {

    private static final double BUNCHING_RATIO_THRESHOLD = 0.08;

    private final LiveVehicleStore liveVehicleStore;
    private final DisruptionService disruptionService;
    private final TransitFlowProperties properties;

    public DelayMonitorWorker(
            LiveVehicleStore liveVehicleStore,
            DisruptionService disruptionService,
            TransitFlowProperties properties
    ) {
        this.liveVehicleStore = liveVehicleStore;
        this.disruptionService = disruptionService;
        this.properties = properties;
    }

    @Scheduled(fixedDelay = 20000, initialDelay = 12000)
    public void inspectNetworkDelays() {
        List<LiveVehicleState> vehicles = liveVehicleStore.findAll();
        List<DisruptionEvent> activeEvents = disruptionService.getActiveDisruptions();
        int threshold = properties.getEta().getDelayAlertThresholdSeconds();

        // 1. Delay anomaly detection
        for (LiveVehicleState v : vehicles) {
            if (v.status() == VehicleStatus.BREAKDOWN || v.routeId() == null) {
                continue;
            }
            if (v.delaySeconds() > threshold) {
                boolean alreadyTracked = activeEvents.stream().anyMatch(e ->
                        (v.vehicleId().equals(e.getVehicleId()) || v.routeId().equals(e.getRouteId()))
                                && e.isAutoDetected()
                                && e.getType() != DisruptionType.BUS_BUNCHING);
                if (!alreadyTracked) {
                    disruptionService.reportDisruption(
                            new DisruptionCreateRequest(
                                    v.routeId(),
                                    v.nextStopId(),
                                    v.vehicleId(),
                                    DisruptionType.TRAFFIC_CONGESTION,
                                    v.delaySeconds() > 480 ? DisruptionSeverity.HIGH : DisruptionSeverity.MEDIUM,
                                    "Auto-detected delay on Route " + v.routeCode(),
                                    String.format("Bus %s delayed by ~%d min approaching %s (speed %.1f km/h).",
                                            v.fleetNumber(), Math.round(v.delaySeconds() / 60.0),
                                            v.nextStopName(), v.speedKmh()),
                                    180,
                                    "DELAY_MONITOR_WORKER"
                            ),
                            true
                    );
                }
            }
        }

        // 2. Bus bunching detection (same route & same direction within <8% corridor gap)
        Map<String, List<LiveVehicleState>> byRouteDir = vehicles.stream()
                .filter(v -> v.routeId() != null && v.status() != VehicleStatus.BREAKDOWN && v.status() != VehicleStatus.OFF_DUTY)
                .collect(Collectors.groupingBy(v -> v.routeId() + ":" + v.directionForward()));

        for (List<LiveVehicleState> group : byRouteDir.values()) {
            if (group.size() < 2) {
                continue;
            }
            group.sort(Comparator.comparingDouble(LiveVehicleState::routeProgressRatio));
            for (int i = 1; i < group.size(); i++) {
                LiveVehicleState a = group.get(i - 1);
                LiveVehicleState b = group.get(i);
                double gap = Math.abs(b.routeProgressRatio() - a.routeProgressRatio());
                if (gap < BUNCHING_RATIO_THRESHOLD) {
                    LiveVehicleState trailing = b.directionForward() ? a : b;
                    boolean alreadyFlagged = activeEvents.stream().anyMatch(e ->
                            e.getType() == DisruptionType.BUS_BUNCHING
                                    && trailing.routeId().equals(e.getRouteId()));
                    if (!alreadyFlagged) {
                        disruptionService.reportDisruption(
                                new DisruptionCreateRequest(
                                        trailing.routeId(),
                                        trailing.nextStopId(),
                                        trailing.vehicleId(),
                                        DisruptionType.BUS_BUNCHING,
                                        DisruptionSeverity.LOW,
                                        "Bus bunching on Route " + trailing.routeCode(),
                                        String.format("%s and %s within %.0f%% corridor gap. Recommended: Hold %s at %s for 2 min.",
                                                a.fleetNumber(), b.fleetNumber(), gap * 100.0,
                                                trailing.fleetNumber(), trailing.nextStopName()),
                                        60,
                                        "HEADWAY_GUARD_WORKER"
                                ),
                                true
                        );
                    }
                }
            }
        }
    }
}
