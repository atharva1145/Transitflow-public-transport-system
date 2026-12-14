package com.transitflow.service;

import com.transitflow.config.TransitFlowProperties;
import com.transitflow.domain.*;
import com.transitflow.dto.GpsIngestRequest;
import com.transitflow.repository.BusVehicleRepository;
import com.transitflow.repository.DisruptionEventRepository;
import com.transitflow.repository.RouteStopRepository;
import com.transitflow.repository.SegmentTravelRecordRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class VehicleSimulatorService {

    private static final ZoneId PUNE_ZONE = ZoneId.of("Asia/Kolkata");

    private final BusVehicleRepository busVehicleRepository;
    private final RouteStopRepository routeStopRepository;
    private final DisruptionEventRepository disruptionRepository;
    private final SegmentTravelRecordRepository segmentRecordRepository;
    private final TelemetryIngestionService ingestionService;
    private final TransitFlowProperties properties;

    private final Map<Long, SimCursor> cursors = new ConcurrentHashMap<>();
    private final AtomicBoolean running = new AtomicBoolean(true);
    private volatile double speedMultiplier = 1.0;
    private final Random random = new Random(42);

    public VehicleSimulatorService(
            BusVehicleRepository busVehicleRepository,
            RouteStopRepository routeStopRepository,
            DisruptionEventRepository disruptionRepository,
            SegmentTravelRecordRepository segmentRecordRepository,
            TelemetryIngestionService ingestionService,
            TransitFlowProperties properties
    ) {
        this.busVehicleRepository = busVehicleRepository;
        this.routeStopRepository = routeStopRepository;
        this.disruptionRepository = disruptionRepository;
        this.segmentRecordRepository = segmentRecordRepository;
        this.ingestionService = ingestionService;
        this.properties = properties;
        this.running.set(properties.getSimulator().isEnabled());
    }

    @Scheduled(fixedDelayString = "${transitflow.simulator.tick-ms:2000}", initialDelay = 1500)
    public void tick() {
        if (!running.get()) {
            return;
        }
        List<BusVehicle> buses = busVehicleRepository.findAll();
        if (buses.isEmpty()) {
            return;
        }

        double dtSeconds = (properties.getSimulator().getTickMs() / 1000.0) * speedMultiplier;
        List<DisruptionEvent> activeDisruptions = disruptionRepository.findByActiveTrueOrderByCreatedAtDesc();

        for (int idx = 0; idx < buses.size(); idx++) {
            BusVehicle bus = buses.get(idx);
            if (bus.getAssignedRoute() == null || bus.getStatus() == VehicleStatus.OFF_DUTY) {
                continue;
            }
            simulateBusStep(bus, idx, dtSeconds, activeDisruptions);
        }
    }

    private void simulateBusStep(
            BusVehicle bus,
            int fleetIndex,
            double dtSeconds,
            List<DisruptionEvent> activeDisruptions
    ) {
        TransitRoute route = bus.getAssignedRoute();
        List<double[]> polyline = GeoUtils.parsePolyline(route.getPolylineJson());
        if (polyline.size() < 2) {
            return;
        }
        double totalLength = Math.max(500.0, GeoUtils.totalPolylineLengthMeters(polyline));
        List<RouteStop> stops = routeStopRepository.findByRouteIdOrderBySequenceOrderAsc(route.getId());

        SimCursor cursor = cursors.computeIfAbsent(bus.getId(), id -> {
            double initialRatio = ((fleetIndex * 0.27) % 0.85) + 0.05;
            boolean forward = (fleetIndex % 2) == 0;
            int occ = 32 + (fleetIndex * 11) % 58;
            int stopIdx = findNearestStopIndex(stops, initialRatio * totalLength);
            return new SimCursor(initialRatio, forward, occ, stopIdx, Instant.now());
        });

        // Broken-down or layover-held vehicle stays stationary
        if (bus.getStatus() == VehicleStatus.BREAKDOWN || bus.getStatus() == VehicleStatus.LAYOVER) {
            GeoUtils.InterpolatedPoint pt = GeoUtils.pointAtRatio(polyline, cursor.ratio);
            ingestionService.ingestGps(
                    new GpsIngestRequest(bus.getId(), bus.getFleetNumber(), route.getId(),
                            pt.latitude(), pt.longitude(), 0.0, pt.heading(),
                            cursor.occupancyPercent, null, Instant.now()),
                    cursor.ratio, cursor.forward
            );
            return;
        }

        boolean hasRouteDisruption = activeDisruptions.stream()
                .anyMatch(d -> route.getId().equals(d.getRouteId()) || bus.getId().equals(d.getVehicleId()));

        double baseSpeedKmh = route.getAvgScheduledSpeedKmh();
        double congestionFactor = hasRouteDisruption ? 0.48 : (0.78 + random.nextDouble() * 0.36);
        double speedKmh = Math.max(8.0, Math.min(44.0, baseSpeedKmh * congestionFactor));

        double distanceStep = (speedKmh / 3.6) * dtSeconds;
        double deltaRatio = distanceStep / totalLength;

        double nextRatio = cursor.forward ? cursor.ratio + deltaRatio : cursor.ratio - deltaRatio;
        if (nextRatio >= 1.0) {
            nextRatio = 1.0;
            cursor.forward = false;
        } else if (nextRatio <= 0.0) {
            nextRatio = 0.0;
            cursor.forward = true;
        }
        cursor.ratio = nextRatio;

        // Check if bus crossed into a new stop zone and log historical segment sample
        if (stops.size() >= 2) {
            int newStopIdx = findNearestStopIndex(stops, cursor.ratio * totalLength);
            if (newStopIdx != cursor.lastStopIdx) {
                recordSegmentSample(route, stops, cursor.lastStopIdx, newStopIdx, cursor.lastStopTime, speedKmh);
                cursor.lastStopIdx = newStopIdx;
                cursor.lastStopTime = Instant.now();

                // Realistic boarding/alighting occupancy adjustment at stops
                int occDelta = random.nextInt(17) - 7;
                cursor.occupancyPercent = Math.max(15, Math.min(97, cursor.occupancyPercent + occDelta));
            }
        }

        GeoUtils.InterpolatedPoint pt = GeoUtils.pointAtRatio(polyline, cursor.ratio);
        double heading = cursor.forward ? pt.heading() : (pt.heading() + 180.0) % 360.0;

        ingestionService.ingestGps(
                new GpsIngestRequest(
                        bus.getId(),
                        bus.getFleetNumber(),
                        route.getId(),
                        pt.latitude(),
                        pt.longitude(),
                        speedKmh,
                        heading,
                        cursor.occupancyPercent,
                        null,
                        Instant.now()
                ),
                cursor.ratio,
                cursor.forward
        );
    }

    private void recordSegmentSample(
            TransitRoute route,
            List<RouteStop> stops,
            int fromIdx,
            int toIdx,
            Instant fromTime,
            double speedKmh
    ) {
        if (fromIdx < 0 || toIdx < 0 || fromIdx >= stops.size() || toIdx >= stops.size()) {
            return;
        }
        RouteStop fromStop = stops.get(fromIdx);
        RouteStop toStop = stops.get(toIdx);
        long actualSec = Math.max(30, Instant.now().getEpochSecond() - fromTime.getEpochSecond());
        double scaledActual = actualSec * speedMultiplier;
        int scheduledMin = Math.abs(toStop.getScheduledMinutesFromStart() - fromStop.getScheduledMinutesFromStart());
        double scheduledSec = Math.max(45.0, scheduledMin * 60.0);

        // Keep simulated record realistic within [0.5x, 2.5x] of scheduled
        double realisticActual = Math.min(scheduledSec * 2.4, Math.max(scheduledSec * 0.65, scaledActual));

        ZonedDateTime nowPune = ZonedDateTime.now(PUNE_ZONE);
        SegmentTravelRecord record = new SegmentTravelRecord();
        record.setRouteId(route.getId());
        record.setFromStopId(fromStop.getStop().getId());
        record.setToStopId(toStop.getStop().getId());
        record.setHourOfDay(nowPune.getHour());
        DayOfWeek dow = nowPune.getDayOfWeek();
        record.setWeekend(dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY);
        record.setActualTravelSeconds(realisticActual);
        record.setScheduledTravelSeconds(scheduledSec);
        record.setAverageSpeedKmh(speedKmh);
        record.setRecordedAt(Instant.now());
        segmentRecordRepository.save(record);
    }

    private int findNearestStopIndex(List<RouteStop> stops, double distanceMeters) {
        int best = 0;
        double bestDiff = Double.MAX_VALUE;
        for (int i = 0; i < stops.size(); i++) {
            double diff = Math.abs(stops.get(i).getDistanceFromStartMeters() - distanceMeters);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = i;
            }
        }
        return best;
    }

    public boolean isRunning() {
        return running.get();
    }

    public void setRunning(boolean value) {
        running.set(value);
    }

    public double getSpeedMultiplier() {
        return speedMultiplier;
    }

    public void setSpeedMultiplier(double multiplier) {
        this.speedMultiplier = Math.max(0.25, Math.min(5.0, multiplier));
    }

    private static final class SimCursor {
        double ratio;
        boolean forward;
        int occupancyPercent;
        int lastStopIdx;
        Instant lastStopTime;

        SimCursor(double ratio, boolean forward, int occupancyPercent, int lastStopIdx, Instant lastStopTime) {
            this.ratio = ratio;
            this.forward = forward;
            this.occupancyPercent = occupancyPercent;
            this.lastStopIdx = lastStopIdx;
            this.lastStopTime = lastStopTime;
        }
    }
}
