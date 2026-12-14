package com.transitflow.service;

import com.transitflow.config.TransitFlowProperties;
import com.transitflow.domain.*;
import com.transitflow.dto.LiveVehicleState;
import com.transitflow.dto.StopEtaPrediction;
import com.transitflow.repository.DisruptionEventRepository;
import com.transitflow.repository.RouteStopRepository;
import com.transitflow.repository.SegmentTravelRecordRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class EtaPredictionService {

    private static final ZoneId PUNE_ZONE = ZoneId.of("Asia/Kolkata");
    private static final double RECENCY_DECAY_PER_HOUR = 0.025;

    private final RouteStopRepository routeStopRepository;
    private final SegmentTravelRecordRepository segmentRecordRepository;
    private final DisruptionEventRepository disruptionRepository;
    private final LiveVehicleStore liveVehicleStore;
    private final TransitFlowProperties properties;

    public EtaPredictionService(
            RouteStopRepository routeStopRepository,
            SegmentTravelRecordRepository segmentRecordRepository,
            DisruptionEventRepository disruptionRepository,
            LiveVehicleStore liveVehicleStore,
            TransitFlowProperties properties
    ) {
        this.routeStopRepository = routeStopRepository;
        this.segmentRecordRepository = segmentRecordRepository;
        this.disruptionRepository = disruptionRepository;
        this.liveVehicleStore = liveVehicleStore;
        this.properties = properties;
    }

    public List<StopEtaPrediction> predictArrivalsAtStop(Long stopId) {
        List<RouteStop> stopAppearances = routeStopRepository.findByStopId(stopId);
        List<StopEtaPrediction> predictions = new ArrayList<>();

        for (RouteStop targetRouteStop : stopAppearances) {
            Long routeId = targetRouteStop.getRoute().getId();
            List<RouteStop> orderedStops = routeStopRepository.findByRouteIdOrderBySequenceOrderAsc(routeId);
            List<LiveVehicleState> activeBuses = liveVehicleStore.findByRouteId(routeId);

            for (LiveVehicleState bus : activeBuses) {
                if (bus.status() == VehicleStatus.BREAKDOWN || bus.status() == VehicleStatus.OFF_DUTY) {
                    continue;
                }
                StopEtaPrediction prediction = computePrediction(bus, targetRouteStop, orderedStops);
                if (prediction != null) {
                    predictions.add(prediction);
                }
            }
        }

        predictions.sort(Comparator.comparingInt(StopEtaPrediction::predictedArrivalSeconds));
        return predictions;
    }

    public List<StopEtaPrediction> predictUpcomingStopsForVehicle(Long vehicleId) {
        LiveVehicleState bus = liveVehicleStore.findByVehicleId(vehicleId).orElse(null);
        if (bus == null || bus.routeId() == null) {
            return List.of();
        }
        List<RouteStop> orderedStops = routeStopRepository.findByRouteIdOrderBySequenceOrderAsc(bus.routeId());
        List<StopEtaPrediction> upcoming = new ArrayList<>();
        for (RouteStop stop : orderedStops) {
            StopEtaPrediction prediction = computePrediction(bus, stop, orderedStops);
            if (prediction != null) {
                upcoming.add(prediction);
            }
        }
        upcoming.sort(Comparator.comparingInt(StopEtaPrediction::predictedArrivalSeconds));
        return upcoming;
    }

    public StopEtaPrediction computePrediction(
            LiveVehicleState bus,
            RouteStop targetRouteStop,
            List<RouteStop> orderedStops
    ) {
        if (orderedStops.isEmpty()) {
            return null;
        }
        double totalRouteDist = Math.max(500.0,
                orderedStops.get(orderedStops.size() - 1).getDistanceFromStartMeters());
        double busDistanceFromStart = Math.max(0.0, Math.min(totalRouteDist, bus.routeProgressRatio() * totalRouteDist));
        double targetDist = targetRouteStop.getDistanceFromStartMeters();

        double distanceRemaining;
        int intermediateStops = 0;

        if (bus.directionForward()) {
            if (targetDist < busDistanceFromStart - 80.0) {
                return null;
            }
            distanceRemaining = Math.max(0.0, targetDist - busDistanceFromStart);
            for (RouteStop rs : orderedStops) {
                if (rs.getDistanceFromStartMeters() > busDistanceFromStart
                        && rs.getDistanceFromStartMeters() < targetDist) {
                    intermediateStops++;
                }
            }
        } else {
            if (targetDist > busDistanceFromStart + 80.0) {
                return null;
            }
            distanceRemaining = Math.max(0.0, busDistanceFromStart - targetDist);
            for (RouteStop rs : orderedStops) {
                if (rs.getDistanceFromStartMeters() < busDistanceFromStart
                        && rs.getDistanceFromStartMeters() > targetDist) {
                    intermediateStops++;
                }
            }
        }

        ZonedDateTime nowPune = ZonedDateTime.now(PUNE_ZONE);
        int hourOfDay = nowPune.getHour();
        DayOfWeek dow = nowPune.getDayOfWeek();
        boolean isWeekend = dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY;

        HistoricalEstimate historical = estimateHistoricalTravelSeconds(
                orderedStops, busDistanceFromStart, targetDist, bus.directionForward(),
                hourOfDay, isWeekend, targetRouteStop.getRoute().getAvgScheduledSpeedKmh()
        );

        double effectiveLiveSpeedKmh = Math.max(7.0, Math.min(55.0, bus.speedKmh() > 1.0 ? bus.speedKmh() : 16.0));
        int liveSpeedSeconds = (int) Math.round(distanceRemaining / (effectiveLiveSpeedKmh / 3.6));

        double histWeight = properties.getEta().getHistoricalWeight();
        double liveWeight = properties.getEta().getLiveWeight();
        if (historical.sampleCount == 0) {
            histWeight = 0.35;
            liveWeight = 0.65;
        }

        double blendedRunSeconds = histWeight * historical.seconds + liveWeight * liveSpeedSeconds;

        double occupancyFactor = switch (bus.occupancyLevel()) {
            case OVERCROWDED -> 1.35;
            case HIGH -> 1.18;
            case MEDIUM -> 1.0;
            case LOW -> 0.85;
        };
        int dwellSeconds = (int) Math.round(
                intermediateStops * properties.getEta().getDefaultDwellSeconds() * occupancyFactor);

        int disruptionPenaltySeconds = calculateDisruptionPenalty(
                bus.routeId(), targetRouteStop.getStop().getId());

        int predictedArrivalSeconds = Math.max(10,
                (int) Math.round(blendedRunSeconds + dwellSeconds + disruptionPenaltySeconds));

        double spreadSec = Math.max(15.0,
                historical.stdDevSeconds + (disruptionPenaltySeconds * 0.25) + (intermediateStops * 10.0));
        int minArrivalSeconds = Math.max(10, (int) Math.round(predictedArrivalSeconds - spreadSec * 0.45));
        int maxArrivalSeconds = Math.max(minArrivalSeconds + 15,
                (int) Math.round(predictedArrivalSeconds + spreadSec * 0.65));

        int scheduledMinutesSpan = Math.abs(
                targetRouteStop.getScheduledMinutesFromStart() - estimateScheduledMinutesAtPos(orderedStops, busDistanceFromStart));
        int scheduledArrivalSeconds = Math.max(10, scheduledMinutesSpan * 60);
        int delaySeconds = predictedArrivalSeconds - scheduledArrivalSeconds;

        double confidence = historical.sampleCount > 0
                ? Math.max(0.66, Math.min(0.96, 0.93 - (disruptionPenaltySeconds > 0 ? 0.12 : 0.0) - (intermediateStops * 0.01)))
                : 0.72;

        String dayLabel = isWeekend ? "Weekend" : "Weekday";
        String basis = historical.sampleCount > 0
                ? String.format("Historical Pattern (%d %s trips @ %02d:00, recency-weighted) + Live GPS",
                historical.sampleCount, dayLabel, hourOfDay)
                : "Schedule Baseline + Live GPS";

        return new StopEtaPrediction(
                bus.vehicleId(),
                bus.fleetNumber(),
                bus.registrationNumber(),
                bus.routeId(),
                bus.routeCode(),
                bus.routeName(),
                bus.routeColor(),
                targetRouteStop.getStop().getId(),
                targetRouteStop.getStop().getName(),
                predictedArrivalSeconds,
                minArrivalSeconds,
                maxArrivalSeconds,
                scheduledArrivalSeconds,
                delaySeconds,
                Math.round(distanceRemaining),
                historical.seconds,
                liveSpeedSeconds,
                dwellSeconds,
                disruptionPenaltySeconds,
                Math.round(confidence * 100.0) / 100.0,
                basis,
                bus.occupancyLevel(),
                bus.occupancyPercent(),
                bus.speedKmh(),
                bus.acBus(),
                bus.electric(),
                Instant.now().plusSeconds(predictedArrivalSeconds)
        );
    }

    public int estimateCorridorHistoricalMinutes(List<RouteStop> orderedStops, int fromIdx, int toIdx) {
        if (orderedStops.size() < 2 || fromIdx == toIdx) {
            return 2;
        }
        ZonedDateTime nowPune = ZonedDateTime.now(PUNE_ZONE);
        int hour = nowPune.getHour();
        boolean weekend = nowPune.getDayOfWeek() == DayOfWeek.SATURDAY || nowPune.getDayOfWeek() == DayOfWeek.SUNDAY;
        double fromDist = orderedStops.get(fromIdx).getDistanceFromStartMeters();
        double toDist = orderedStops.get(toIdx).getDistanceFromStartMeters();
        boolean forward = toIdx > fromIdx;
        HistoricalEstimate est = estimateHistoricalTravelSeconds(
                orderedStops, fromDist, toDist, forward, hour, weekend,
                orderedStops.get(0).getRoute().getAvgScheduledSpeedKmh()
        );
        int stopHops = Math.abs(toIdx - fromIdx);
        int dwell = stopHops * properties.getEta().getDefaultDwellSeconds();
        int penalty = calculateDisruptionPenalty(orderedStops.get(0).getRoute().getId(),
                orderedStops.get(toIdx).getStop().getId());
        return Math.max(2, (int) Math.round((est.seconds + dwell + penalty) / 60.0));
    }

    private HistoricalEstimate estimateHistoricalTravelSeconds(
            List<RouteStop> orderedStops,
            double busDist,
            double targetDist,
            boolean forward,
            int hourOfDay,
            boolean isWeekend,
            double fallbackSpeedKmh
    ) {
        if (orderedStops.size() < 2) {
            double dist = Math.abs(targetDist - busDist);
            return new HistoricalEstimate((int) Math.round(dist / (fallbackSpeedKmh / 3.6)), 20.0, 0);
        }

        double totalHistoricalSec = 0.0;
        double totalVariance = 0.0;
        long totalSamples = 0;
        Instant now = Instant.now();

        for (int i = 0; i < orderedStops.size() - 1; i++) {
            RouteStop a = forward ? orderedStops.get(i) : orderedStops.get(i + 1);
            RouteStop b = forward ? orderedStops.get(i + 1) : orderedStops.get(i);
            double segStart = Math.min(a.getDistanceFromStartMeters(), b.getDistanceFromStartMeters());
            double segEnd = Math.max(a.getDistanceFromStartMeters(), b.getDistanceFromStartMeters());
            double windowStart = Math.min(busDist, targetDist);
            double windowEnd = Math.max(busDist, targetDist);

            double overlapStart = Math.max(segStart, windowStart);
            double overlapEnd = Math.min(segEnd, windowEnd);
            if (overlapEnd <= overlapStart) {
                continue;
            }
            double segLength = Math.max(1.0, segEnd - segStart);
            double fraction = (overlapEnd - overlapStart) / segLength;

            List<SegmentTravelRecord> records = lookupSegmentRecords(
                    a.getRoute().getId(), a.getStop().getId(), b.getStop().getId(), hourOfDay, isWeekend);

            if (!records.isEmpty()) {
                double weightedSum = 0.0;
                double weightSum = 0.0;
                for (SegmentTravelRecord rec : records) {
                    double ageHours = Math.max(0.0,
                            Duration.between(rec.getRecordedAt(), now).toMinutes() / 60.0);
                    double w = Math.exp(-RECENCY_DECAY_PER_HOUR * Math.min(ageHours, 168.0));
                    weightedSum += rec.getActualTravelSeconds() * w;
                    weightSum += w;
                }
                double meanSec = weightSum > 0 ? weightedSum / weightSum : (segLength / (fallbackSpeedKmh / 3.6));
                double varSum = 0.0;
                for (SegmentTravelRecord rec : records) {
                    double diff = rec.getActualTravelSeconds() - meanSec;
                    varSum += diff * diff;
                }
                double segVariance = records.size() > 1 ? varSum / records.size() : Math.pow(meanSec * 0.12, 2);

                totalHistoricalSec += meanSec * fraction;
                totalVariance += segVariance * fraction;
                totalSamples += records.size();
            } else {
                double fallbackSec = (overlapEnd - overlapStart) / (Math.max(12.0, fallbackSpeedKmh) / 3.6);
                totalHistoricalSec += fallbackSec;
                totalVariance += Math.pow(fallbackSec * 0.18, 2);
            }
        }

        if (totalSamples == 0) {
            // If bus is already arriving right at the target stop (< 1m window), sample the nearest adjacent segment
            RouteStop from = orderedStops.get(0);
            RouteStop to = orderedStops.get(1);
            List<SegmentTravelRecord> fallbackRecords = lookupSegmentRecords(
                    from.getRoute().getId(), from.getStop().getId(), to.getStop().getId(), hourOfDay, isWeekend);
            totalSamples = fallbackRecords.size();
        }

        return new HistoricalEstimate(
                (int) Math.round(totalHistoricalSec),
                Math.sqrt(Math.max(0.0, totalVariance)),
                totalSamples
        );
    }

    private List<SegmentTravelRecord> lookupSegmentRecords(
            Long routeId,
            Long fromStopId,
            Long toStopId,
            int hourOfDay,
            boolean isWeekend
    ) {
        List<SegmentTravelRecord> records = segmentRecordRepository
                .findByRouteIdAndFromStopIdAndToStopIdAndHourOfDayAndWeekend(
                        routeId, fromStopId, toStopId, hourOfDay, isWeekend);
        if (records.isEmpty()) {
            records = segmentRecordRepository.findByRouteIdAndFromStopIdAndToStopIdAndHourOfDay(
                    routeId, fromStopId, toStopId, hourOfDay);
        }
        if (records.isEmpty()) {
            records = segmentRecordRepository.findByRouteIdAndFromStopIdAndToStopId(
                    routeId, fromStopId, toStopId);
        }
        if (records.isEmpty()) {
            records = segmentRecordRepository.findByRouteIdAndFromStopIdAndToStopId(
                    routeId, toStopId, fromStopId);
        }
        return records;
    }

    private int estimateScheduledMinutesAtPos(List<RouteStop> orderedStops, double busDist) {
        if (orderedStops.isEmpty()) {
            return 0;
        }
        for (int i = 0; i < orderedStops.size() - 1; i++) {
            RouteStop a = orderedStops.get(i);
            RouteStop b = orderedStops.get(i + 1);
            if (busDist >= a.getDistanceFromStartMeters() && busDist <= b.getDistanceFromStartMeters()) {
                double span = Math.max(1.0, b.getDistanceFromStartMeters() - a.getDistanceFromStartMeters());
                double ratio = (busDist - a.getDistanceFromStartMeters()) / span;
                return (int) Math.round(a.getScheduledMinutesFromStart()
                        + ratio * (b.getScheduledMinutesFromStart() - a.getScheduledMinutesFromStart()));
            }
        }
        return orderedStops.get(orderedStops.size() - 1).getScheduledMinutesFromStart();
    }

    private int calculateDisruptionPenalty(Long routeId, Long stopId) {
        List<DisruptionEvent> active = disruptionRepository.findByActiveTrueOrderByCreatedAtDesc();
        int penalty = 0;
        for (DisruptionEvent event : active) {
            boolean affectsRoute = event.getRouteId() != null && event.getRouteId().equals(routeId);
            boolean affectsStop = event.getStopId() != null && event.getStopId().equals(stopId);
            if (affectsRoute || affectsStop) {
                penalty += event.getDelayPenaltySeconds();
            }
        }
        return Math.min(penalty, 1800);
    }

    private record HistoricalEstimate(int seconds, double stdDevSeconds, long sampleCount) {
    }
}
