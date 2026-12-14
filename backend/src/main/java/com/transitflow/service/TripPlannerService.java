package com.transitflow.service;

import com.transitflow.domain.RouteStop;
import com.transitflow.domain.TransitRoute;
import com.transitflow.dto.StopEtaPrediction;
import com.transitflow.dto.TripPlanOption;
import com.transitflow.dto.TripPlanOption.TripLeg;
import com.transitflow.repository.RouteStopRepository;
import com.transitflow.repository.TransitRouteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@Transactional(readOnly = true)
public class TripPlannerService {

    private final TransitRouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final EtaPredictionService etaPredictionService;

    public TripPlannerService(
            TransitRouteRepository routeRepository,
            RouteStopRepository routeStopRepository,
            EtaPredictionService etaPredictionService
    ) {
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.etaPredictionService = etaPredictionService;
    }

    public List<TripPlanOption> planTrip(Long fromStopId, Long toStopId) {
        if (fromStopId == null || toStopId == null || fromStopId.equals(toStopId)) {
            throw new IllegalArgumentException("Origin and destination stops must be different");
        }

        List<TransitRoute> routes = routeRepository.findByActiveTrueOrderByRouteCodeAsc();
        Map<Long, List<RouteStop>> routeStopsMap = new HashMap<>();
        for (TransitRoute r : routes) {
            routeStopsMap.put(r.getId(), routeStopRepository.findByRouteIdOrderBySequenceOrderAsc(r.getId()));
        }

        List<StopEtaPrediction> originArrivals = etaPredictionService.predictArrivalsAtStop(fromStopId);
        List<TripPlanOption> options = new ArrayList<>();

        // 1. Direct Routes
        for (TransitRoute route : routes) {
            List<RouteStop> stops = routeStopsMap.get(route.getId());
            int fromIdx = indexOfStop(stops, fromStopId);
            int toIdx = indexOfStop(stops, toStopId);
            if (fromIdx >= 0 && toIdx >= 0) {
                TripLeg leg = buildLeg(route, stops, fromIdx, toIdx, originArrivals);
                int totalMin = leg.waitMinutes() + leg.estimatedMinutes();
                options.add(new TripPlanOption(
                        "DIRECT",
                        totalMin,
                        (int) Math.round(leg.distanceMeters()),
                        0,
                        String.format("Direct Route %s (%d stops, ~%d min total)",
                                route.getRouteCode(), leg.stopCount(), totalMin),
                        List.of(leg)
                ));
            }
        }

        // 2. One-Transfer Routes through shared hubs
        for (TransitRoute firstRoute : routes) {
            List<RouteStop> firstStops = routeStopsMap.get(firstRoute.getId());
            int fromIdx = indexOfStop(firstStops, fromStopId);
            if (fromIdx < 0) continue;

            for (TransitRoute secondRoute : routes) {
                if (firstRoute.getId().equals(secondRoute.getId())) continue;
                List<RouteStop> secondStops = routeStopsMap.get(secondRoute.getId());
                int toIdx = indexOfStop(secondStops, toStopId);
                if (toIdx < 0) continue;

                // Find best shared transfer hub
                for (int h1 = 0; h1 < firstStops.size(); h1++) {
                    if (h1 == fromIdx) continue;
                    Long hubId = firstStops.get(h1).getStop().getId();
                    if (hubId.equals(toStopId)) continue;
                    int h2 = indexOfStop(secondStops, hubId);
                    if (h2 < 0 || h2 == toIdx) continue;

                    TripLeg leg1 = buildLeg(firstRoute, firstStops, fromIdx, h1, originArrivals);
                    TripLeg leg2 = buildLeg(secondRoute, secondStops, h2, toIdx, List.of());
                    int transferWait = Math.max(3, secondRoute.getHeadwayMinutes() / 2);
                    TripLeg leg2WithWait = new TripLeg(
                            leg2.routeId(), leg2.routeCode(), leg2.routeName(), leg2.routeColor(),
                            leg2.fromStopId(), leg2.fromStopName(), leg2.toStopId(), leg2.toStopName(),
                            leg2.stopCount(), leg2.estimatedMinutes(), transferWait, leg2.distanceMeters(),
                            leg2.nextBusFleet(), leg2.nextBusEtaMinutes(), leg2.nextBusOccupancy()
                    );

                    int totalMin = leg1.waitMinutes() + leg1.estimatedMinutes()
                            + transferWait + leg2WithWait.estimatedMinutes();
                    int totalDist = (int) Math.round(leg1.distanceMeters() + leg2WithWait.distanceMeters());

                    options.add(new TripPlanOption(
                            "ONE_TRANSFER",
                            totalMin,
                            totalDist,
                            1,
                            String.format("Route %s → transfer at %s → Route %s (~%d min)",
                                    firstRoute.getRouteCode(),
                                    firstStops.get(h1).getStop().getName(),
                                    secondRoute.getRouteCode(),
                                    totalMin),
                            List.of(leg1, leg2WithWait)
                    ));
                    break; // Keep first/closest hub between this route pair
                }
            }
        }

        options.sort(Comparator.comparingInt(TripPlanOption::transferCount)
                .thenComparingInt(TripPlanOption::totalEstimatedMinutes));
        return options.stream().limit(6).toList();
    }

    private TripLeg buildLeg(
            TransitRoute route,
            List<RouteStop> stops,
            int fromIdx,
            int toIdx,
            List<StopEtaPrediction> originArrivals
    ) {
        RouteStop fromRs = stops.get(fromIdx);
        RouteStop toRs = stops.get(toIdx);
        double distMeters = Math.abs(toRs.getDistanceFromStartMeters() - fromRs.getDistanceFromStartMeters());
        int estMinutes = etaPredictionService.estimateCorridorHistoricalMinutes(stops, fromIdx, toIdx);

        Optional<StopEtaPrediction> matchingBus = originArrivals.stream()
                .filter(p -> route.getId().equals(p.routeId()))
                .findFirst();

        int waitMinutes = matchingBus
                .map(p -> Math.max(1, (int) Math.round(p.predictedArrivalSeconds() / 60.0)))
                .orElse(Math.max(3, route.getHeadwayMinutes() / 2));

        return new TripLeg(
                route.getId(),
                route.getRouteCode(),
                route.getName(),
                route.getColorHex(),
                fromRs.getStop().getId(),
                fromRs.getStop().getName(),
                toRs.getStop().getId(),
                toRs.getStop().getName(),
                Math.abs(toIdx - fromIdx),
                estMinutes,
                waitMinutes,
                Math.round(distMeters),
                matchingBus.map(StopEtaPrediction::fleetNumber).orElse(null),
                matchingBus.map(p -> Math.max(1, (int) Math.round(p.predictedArrivalSeconds() / 60.0))).orElse(null),
                matchingBus.map(p -> p.occupancyLevel().name()).orElse(null)
        );
    }

    private int indexOfStop(List<RouteStop> stops, Long stopId) {
        for (int i = 0; i < stops.size(); i++) {
            if (stops.get(i).getStop().getId().equals(stopId)) {
                return i;
            }
        }
        return -1;
    }
}
