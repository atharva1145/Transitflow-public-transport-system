package com.transitflow.service;

import com.transitflow.domain.*;
import com.transitflow.dto.GpsIngestRequest;
import com.transitflow.dto.LiveVehicleState;
import com.transitflow.dto.StopEtaPrediction;
import com.transitflow.repository.*;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TelemetryIngestionService {

    private final BusVehicleRepository busVehicleRepository;
    private final TransitRouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final TelemetrySampleRepository telemetrySampleRepository;
    private final LiveVehicleStore liveVehicleStore;
    private final EtaPredictionService etaPredictionService;
    private final NotificationService notificationService;
    private final SimpMessagingTemplate messagingTemplate;

    // Cooldown tracker so passenger subscriptions do not spam every 2s tick
    private final Map<String, Instant> notificationCooldowns = new ConcurrentHashMap<>();
    private final Map<Long, Instant> lastSamplePersistedAt = new ConcurrentHashMap<>();

    public TelemetryIngestionService(
            BusVehicleRepository busVehicleRepository,
            TransitRouteRepository routeRepository,
            RouteStopRepository routeStopRepository,
            TelemetrySampleRepository telemetrySampleRepository,
            LiveVehicleStore liveVehicleStore,
            EtaPredictionService etaPredictionService,
            NotificationService notificationService,
            SimpMessagingTemplate messagingTemplate
    ) {
        this.busVehicleRepository = busVehicleRepository;
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.telemetrySampleRepository = telemetrySampleRepository;
        this.liveVehicleStore = liveVehicleStore;
        this.etaPredictionService = etaPredictionService;
        this.notificationService = notificationService;
        this.messagingTemplate = messagingTemplate;
    }

    public LiveVehicleState ingestGps(GpsIngestRequest req, Double explicitProgressRatio, Boolean explicitForward) {
        BusVehicle bus = resolveBus(req);
        TransitRoute route = req.routeId() != null
                ? routeRepository.findById(req.routeId()).orElse(bus.getAssignedRoute())
                : bus.getAssignedRoute();

        Instant now = req.timestamp() != null ? req.timestamp() : Instant.now();
        double speedKmh = req.speedKmh() != null ? Math.max(0.0, req.speedKmh()) : 20.0;
        double heading = req.heading() != null ? req.heading() : 0.0;

        int occupancyPercent = req.occupancyPercent() != null
                ? Math.max(0, Math.min(100, req.occupancyPercent()))
                : (req.passengerCount() != null
                ? Math.min(100, (int) Math.round(req.passengerCount() * 100.0 / Math.max(1, bus.getCapacity())))
                : 45);
        int passengerCount = req.passengerCount() != null
                ? req.passengerCount()
                : (int) Math.round((occupancyPercent / 100.0) * bus.getCapacity());

        OccupancyLevel occupancyLevel = OccupancyLevel.fromPercent(occupancyPercent);

        double progressRatio = 0.0;
        boolean directionForward = explicitForward != null ? explicitForward : true;
        int currentStopSeq = 1;
        Long nextStopId = null;
        String nextStopName = "Terminus";
        int etaNextSec = 0;
        int delaySec = 0;

        if (route != null) {
            List<double[]> polyline = GeoUtils.parsePolyline(route.getPolylineJson());
            progressRatio = explicitProgressRatio != null
                    ? explicitProgressRatio
                    : GeoUtils.projectRatioAlongPolyline(polyline, req.latitude(), req.longitude());

            List<RouteStop> stops = routeStopRepository.findByRouteIdOrderBySequenceOrderAsc(route.getId());
            if (!stops.isEmpty()) {
                double totalDist = Math.max(1.0, stops.get(stops.size() - 1).getDistanceFromStartMeters());
                double busDist = progressRatio * totalDist;

                RouteStop nearestOrNext = findNextStop(stops, busDist, directionForward);
                currentStopSeq = nearestOrNext.getSequenceOrder();
                nextStopId = nearestOrNext.getStop().getId();
                nextStopName = nearestOrNext.getStop().getName();

                LiveVehicleState provisional = new LiveVehicleState(
                        bus.getId(), bus.getFleetNumber(), bus.getRegistrationNumber(),
                        route.getId(), route.getRouteCode(), route.getName(), route.getColorHex(),
                        bus.getDepot(), req.latitude(), req.longitude(), speedKmh, heading,
                        occupancyPercent, passengerCount, bus.getCapacity(), occupancyLevel,
                        bus.getStatus(), bus.isAcBus(), bus.isElectric(),
                        currentStopSeq, nextStopId, nextStopName, 0, 0,
                        progressRatio, directionForward, now
                );

                StopEtaPrediction nextPrediction = etaPredictionService.computePrediction(provisional, nearestOrNext, stops);
                if (nextPrediction != null) {
                    etaNextSec = nextPrediction.predictedArrivalSeconds();
                    delaySec = nextPrediction.delaySeconds();
                }
            }
        }

        VehicleStatus effectiveStatus = bus.getStatus();
        if (effectiveStatus == VehicleStatus.IN_SERVICE && delaySec > 240) {
            effectiveStatus = VehicleStatus.DELAYED;
        }

        LiveVehicleState state = new LiveVehicleState(
                bus.getId(),
                bus.getFleetNumber(),
                bus.getRegistrationNumber(),
                route != null ? route.getId() : null,
                route != null ? route.getRouteCode() : "UNASSIGNED",
                route != null ? route.getName() : "Unassigned",
                route != null ? route.getColorHex() : "#64748b",
                bus.getDepot(),
                req.latitude(),
                req.longitude(),
                Math.round(speedKmh * 10.0) / 10.0,
                Math.round(heading * 10.0) / 10.0,
                occupancyPercent,
                passengerCount,
                bus.getCapacity(),
                occupancyLevel,
                effectiveStatus,
                bus.isAcBus(),
                bus.isElectric(),
                currentStopSeq,
                nextStopId,
                nextStopName,
                etaNextSec,
                delaySec,
                Math.round(progressRatio * 1000.0) / 1000.0,
                directionForward,
                now
        );

        liveVehicleStore.save(state);
        persistTelemetryThrottled(state, now);
        evaluatePassengerSubscriptions(state);

        messagingTemplate.convertAndSend("/topic/vehicles", state);
        if (state.routeId() != null) {
            messagingTemplate.convertAndSend("/topic/vehicles/route/" + state.routeId(), state);
        }
        return state;
    }

    private BusVehicle resolveBus(GpsIngestRequest req) {
        if (req.vehicleId() != null) {
            return busVehicleRepository.findById(req.vehicleId())
                    .orElseThrow(() -> new IllegalArgumentException("Vehicle not found: " + req.vehicleId()));
        }
        if (req.fleetNumber() != null && !req.fleetNumber().isBlank()) {
            return busVehicleRepository.findByFleetNumber(req.fleetNumber())
                    .orElseThrow(() -> new IllegalArgumentException("Fleet vehicle not found: " + req.fleetNumber()));
        }
        throw new IllegalArgumentException("Either vehicleId or fleetNumber is required");
    }

    private RouteStop findNextStop(List<RouteStop> stops, double busDist, boolean forward) {
        if (forward) {
            for (RouteStop rs : stops) {
                if (rs.getDistanceFromStartMeters() >= busDist - 40.0) {
                    return rs;
                }
            }
            return stops.get(stops.size() - 1);
        } else {
            for (int i = stops.size() - 1; i >= 0; i--) {
                RouteStop rs = stops.get(i);
                if (rs.getDistanceFromStartMeters() <= busDist + 40.0) {
                    return rs;
                }
            }
            return stops.get(0);
        }
    }

    private void persistTelemetryThrottled(LiveVehicleState state, Instant now) {
        Instant last = lastSamplePersistedAt.get(state.vehicleId());
        if (last != null && now.minusSeconds(12).isBefore(last)) {
            return;
        }
        lastSamplePersistedAt.put(state.vehicleId(), now);

        TelemetrySample sample = new TelemetrySample();
        sample.setVehicleId(state.vehicleId());
        sample.setRouteId(state.routeId());
        sample.setLatitude(state.latitude());
        sample.setLongitude(state.longitude());
        sample.setSpeedKmh(state.speedKmh());
        sample.setHeading(state.heading());
        sample.setOccupancyPercent(state.occupancyPercent());
        sample.setPassengerCount(state.passengerCount());
        sample.setRecordedAt(now);
        telemetrySampleRepository.save(sample);
    }

    private void evaluatePassengerSubscriptions(LiveVehicleState state) {
        if (state.routeId() == null) {
            return;
        }
        List<PassengerAlertSubscription> subs = notificationService.getActiveSubscriptions();
        Instant now = Instant.now();

        for (PassengerAlertSubscription sub : subs) {
            boolean matchesRoute = sub.getRouteId() == null || sub.getRouteId().equals(state.routeId());
            boolean matchesStop = sub.getStopId() == null || sub.getStopId().equals(state.nextStopId());
            if (!matchesRoute || !matchesStop) {
                continue;
            }

            if (state.nextStopId() != null && state.etaToNextStopSeconds() > 0
                    && state.etaToNextStopSeconds() <= sub.getNotifyMinutesBefore() * 60) {
                String key = "ARR-" + sub.getId() + "-" + state.vehicleId() + "-" + state.nextStopId();
                if (canNotify(key, now, 180)) {
                    notificationService.emitNotification(
                            sub.getId(), state.routeId(), state.nextStopId(), state.vehicleId(),
                            "Bus " + state.routeCode() + " arriving soon",
                            String.format("Bus %s (%s) is ~%d min away from %s (%d%% full).",
                                    state.fleetNumber(), state.registrationNumber(),
                                    Math.max(1, Math.round(state.etaToNextStopSeconds() / 60.0)),
                                    state.nextStopName(), state.occupancyPercent()),
                            "INFO", "ARRIVAL"
                    );
                }
            }

            if (sub.isNotifyOnOvercrowding() && state.occupancyLevel() == OccupancyLevel.OVERCROWDED) {
                String key = "CROWD-" + sub.getId() + "-" + state.vehicleId();
                if (canNotify(key, now, 240)) {
                    notificationService.emitNotification(
                            sub.getId(), state.routeId(), state.nextStopId(), state.vehicleId(),
                            "Overcrowding Alert: Route " + state.routeCode(),
                            String.format("Bus %s is at %d%% capacity (%s). Consider the next bus.",
                                    state.fleetNumber(), state.occupancyPercent(), state.routeName()),
                            "WARNING", "OVERCROWDING"
                    );
                }
            }

            if (sub.isNotifyOnDelay() && state.delaySeconds() >= 300) {
                String key = "DELAY-" + sub.getId() + "-" + state.vehicleId();
                if (canNotify(key, now, 300)) {
                    notificationService.emitNotification(
                            sub.getId(), state.routeId(), state.nextStopId(), state.vehicleId(),
                            "Delay Alert: Route " + state.routeCode(),
                            String.format("Bus %s running %d min behind schedule near %s.",
                                    state.fleetNumber(), Math.round(state.delaySeconds() / 60.0), state.nextStopName()),
                            "WARNING", "DELAY"
                    );
                }
            }
        }
    }

    private boolean canNotify(String key, Instant now, long cooldownSeconds) {
        Instant last = notificationCooldowns.get(key);
        if (last != null && now.minusSeconds(cooldownSeconds).isBefore(last)) {
            return false;
        }
        notificationCooldowns.put(key, now);
        return true;
    }
}
