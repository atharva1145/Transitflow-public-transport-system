package com.transitflow.service;

import com.transitflow.domain.*;
import com.transitflow.dto.HourlyPatternPoint;
import com.transitflow.dto.LiveVehicleState;
import com.transitflow.dto.RouteAnalyticsDto;
import com.transitflow.dto.SystemOverviewDto;
import com.transitflow.repository.*;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
public class AnalyticsService {

    private final TransitRouteRepository routeRepository;
    private final TransitStopRepository stopRepository;
    private final BusVehicleRepository busVehicleRepository;
    private final SegmentTravelRecordRepository segmentRecordRepository;
    private final DisruptionEventRepository disruptionRepository;
    private final LiveVehicleStore liveVehicleStore;
    private final VehicleSimulatorService simulatorService;

    public AnalyticsService(
            TransitRouteRepository routeRepository,
            TransitStopRepository stopRepository,
            BusVehicleRepository busVehicleRepository,
            SegmentTravelRecordRepository segmentRecordRepository,
            DisruptionEventRepository disruptionRepository,
            LiveVehicleStore liveVehicleStore,
            VehicleSimulatorService simulatorService
    ) {
        this.routeRepository = routeRepository;
        this.stopRepository = stopRepository;
        this.busVehicleRepository = busVehicleRepository;
        this.segmentRecordRepository = segmentRecordRepository;
        this.disruptionRepository = disruptionRepository;
        this.liveVehicleStore = liveVehicleStore;
        this.simulatorService = simulatorService;
    }

    public SystemOverviewDto getSystemOverview() {
        List<TransitRoute> routes = routeRepository.findAll();
        List<BusVehicle> allBuses = busVehicleRepository.findAll();
        List<LiveVehicleState> liveVehicles = liveVehicleStore.findAll();
        List<DisruptionEvent> activeDisruptions = disruptionRepository.findByActiveTrueOrderByCreatedAtDesc();

        int delayedBuses = (int) liveVehicles.stream()
                .filter(v -> v.delaySeconds() > 180 || v.status() == VehicleStatus.DELAYED)
                .count();
        int overcrowdedBuses = (int) liveVehicles.stream()
                .filter(v -> v.occupancyLevel() == OccupancyLevel.OVERCROWDED || v.occupancyLevel() == OccupancyLevel.HIGH)
                .count();

        double avgSpeed = liveVehicles.stream()
                .mapToDouble(LiveVehicleState::speedKmh)
                .average()
                .orElse(21.5);

        List<RouteAnalyticsDto> routeAnalytics = routes.stream()
                .map(r -> computeRouteAnalytics(r, liveVehicles, activeDisruptions))
                .sorted(Comparator.comparing(RouteAnalyticsDto::routeCode))
                .toList();

        double networkOtp = routeAnalytics.stream()
                .mapToDouble(RouteAnalyticsDto::onTimePerformancePercent)
                .average()
                .orElse(84.0);

        List<HourlyPatternPoint> networkHourly = toHourlyPatternPoints(
                segmentRecordRepository.aggregateHourlyPerformance(null));

        return new SystemOverviewDto(
                routes.size(),
                (int) stopRepository.count(),
                allBuses.size(),
                liveVehicles.size(),
                delayedBuses,
                overcrowdedBuses,
                activeDisruptions.size(),
                segmentRecordRepository.count(),
                Math.round(networkOtp * 10.0) / 10.0,
                Math.round(avgSpeed * 10.0) / 10.0,
                simulatorService.isRunning(),
                simulatorService.getSpeedMultiplier(),
                routeAnalytics,
                networkHourly
        );
    }

    public RouteAnalyticsDto getRouteAnalytics(Long routeId) {
        TransitRoute route = routeRepository.findById(routeId)
                .orElseThrow(() -> new IllegalArgumentException("Route not found: " + routeId));
        return computeRouteAnalytics(
                route,
                liveVehicleStore.findAll(),
                disruptionRepository.findByActiveTrueOrderByCreatedAtDesc()
        );
    }

    private RouteAnalyticsDto computeRouteAnalytics(
            TransitRoute route,
            List<LiveVehicleState> liveVehicles,
            List<DisruptionEvent> activeDisruptions
    ) {
        List<SegmentTravelRecord> records = segmentRecordRepository.findByRouteId(route.getId());
        List<LiveVehicleState> routeLive = liveVehicles.stream()
                .filter(v -> route.getId().equals(v.routeId()))
                .toList();

        long onTimeCount = records.stream()
                .filter(r -> (r.getActualTravelSeconds() - r.getScheduledTravelSeconds()) <= 90.0)
                .count();
        double otpPercent = records.isEmpty() ? 86.0 : (onTimeCount * 100.0 / records.size());

        double avgDelay = records.stream()
                .mapToDouble(r -> Math.max(0.0, r.getActualTravelSeconds() - r.getScheduledTravelSeconds()))
                .average()
                .orElse(45.0);

        double avgSpeed = !routeLive.isEmpty()
                ? routeLive.stream().mapToDouble(LiveVehicleState::speedKmh).average().orElse(route.getAvgScheduledSpeedKmh())
                : records.stream().mapToDouble(SegmentTravelRecord::getAverageSpeedKmh).average().orElse(route.getAvgScheduledSpeedKmh());

        double avgOccupancy = routeLive.stream()
                .mapToDouble(LiveVehicleState::occupancyPercent)
                .average()
                .orElse(48.0);

        int routeDisruptions = (int) activeDisruptions.stream()
                .filter(d -> route.getId().equals(d.getRouteId()))
                .count();

        double headwayReg = computeHeadwayRegularity(routeLive);

        List<HourlyPatternPoint> hourly = toHourlyPatternPoints(
                segmentRecordRepository.aggregateHourlyPerformance(route.getId()));

        return new RouteAnalyticsDto(
                route.getId(),
                route.getRouteCode(),
                route.getName(),
                route.getColorHex(),
                Math.round(otpPercent * 10.0) / 10.0,
                Math.round(avgDelay * 10.0) / 10.0,
                Math.round(avgSpeed * 10.0) / 10.0,
                Math.round(headwayReg * 10.0) / 10.0,
                Math.round(avgOccupancy * 10.0) / 10.0,
                routeLive.size(),
                routeDisruptions,
                records.size(),
                hourly
        );
    }

    private double computeHeadwayRegularity(List<LiveVehicleState> routeLive) {
        if (routeLive.size() < 2) {
            return 90.0;
        }
        List<Double> ratios = routeLive.stream()
                .map(LiveVehicleState::routeProgressRatio)
                .sorted()
                .toList();
        double idealGap = 1.0 / ratios.size();
        double totalDeviation = 0.0;
        for (int i = 1; i < ratios.size(); i++) {
            totalDeviation += Math.abs((ratios.get(i) - ratios.get(i - 1)) - idealGap);
        }
        return Math.max(45.0, Math.min(99.0, 100.0 - (totalDeviation * 90.0)));
    }

    private List<HourlyPatternPoint> toHourlyPatternPoints(List<Object[]> rows) {
        List<HourlyPatternPoint> result = new ArrayList<>();
        for (Object[] row : rows) {
            int hour = ((Number) row[0]).intValue();
            double avgDelay = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
            double avgSpeed = row[2] != null ? ((Number) row[2]).doubleValue() : 20.0;
            long count = ((Number) row[3]).longValue();
            result.add(new HourlyPatternPoint(
                    hour,
                    String.format("%02d:00", hour),
                    Math.round(avgDelay * 10.0) / 10.0,
                    Math.round(avgSpeed * 10.0) / 10.0,
                    count
            ));
        }
        return result;
    }
}
