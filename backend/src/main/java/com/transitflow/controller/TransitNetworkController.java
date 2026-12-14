package com.transitflow.controller;

import com.transitflow.domain.*;
import com.transitflow.dto.*;
import com.transitflow.repository.*;
import com.transitflow.service.*;
import jakarta.validation.Valid;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class TransitNetworkController {

    private final TransitRouteRepository routeRepository;
    private final TransitStopRepository stopRepository;
    private final RouteStopRepository routeStopRepository;
    private final BusVehicleRepository busVehicleRepository;
    private final LiveVehicleStore liveVehicleStore;
    private final SpatialStopService spatialStopService;
    private final EtaPredictionService etaPredictionService;
    private final TripPlannerService tripPlannerService;
    private final OsrmRoutingService osrmRoutingService;

    public TransitNetworkController(
            TransitRouteRepository routeRepository,
            TransitStopRepository stopRepository,
            RouteStopRepository routeStopRepository,
            BusVehicleRepository busVehicleRepository,
            LiveVehicleStore liveVehicleStore,
            SpatialStopService spatialStopService,
            EtaPredictionService etaPredictionService,
            TripPlannerService tripPlannerService,
            OsrmRoutingService osrmRoutingService
    ) {
        this.routeRepository = routeRepository;
        this.stopRepository = stopRepository;
        this.routeStopRepository = routeStopRepository;
        this.busVehicleRepository = busVehicleRepository;
        this.liveVehicleStore = liveVehicleStore;
        this.spatialStopService = spatialStopService;
        this.etaPredictionService = etaPredictionService;
        this.tripPlannerService = tripPlannerService;
        this.osrmRoutingService = osrmRoutingService;
    }

    @GetMapping("/routes")
    public List<RouteDto> listRoutes() {
        List<LiveVehicleState> live = liveVehicleStore.findAll();
        return routeRepository.findByActiveTrueOrderByRouteCodeAsc().stream()
                .map(r -> toRouteDto(r, live))
                .toList();
    }

    @GetMapping("/routes/plan")
    public List<TripPlanOption> planTrip(
            @RequestParam Long fromStopId,
            @RequestParam Long toStopId
    ) {
        return tripPlannerService.planTrip(fromStopId, toStopId);
    }

    @GetMapping("/routes/{id}")
    public RouteDto getRoute(@PathVariable Long id) {
        TransitRoute route = routeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Route not found: " + id));
        return toRouteDto(route, liveVehicleStore.findByRouteId(id));
    }

    @PostMapping("/routes/{id}/snap-to-roads")
    @Transactional
    public RouteDto snapRouteToRoads(@PathVariable Long id) {
        TransitRoute route = routeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Route not found: " + id));
        List<RouteStop> rStops = routeStopRepository.findByRouteIdOrderBySequenceOrderAsc(id);
        List<TransitStop> stops = rStops.stream().map(RouteStop::getStop).toList();
        List<double[]> snapped = osrmRoutingService.snapStopsToRoads(stops);
        if (snapped.size() >= 2) {
            route.setPolylineJson(GeoUtils.toPolylineJson(snapped));
            routeRepository.save(route);
        }
        return toRouteDto(route, liveVehicleStore.findByRouteId(id));
    }

    @PostMapping("/routes")
    @Transactional
    public RouteDto createRoute(@Valid @RequestBody RouteCreateRequest req) {
        if (routeRepository.findByRouteCode(req.routeCode()).isPresent()) {
            throw new IllegalArgumentException("Route code already exists: " + req.routeCode());
        }
        TransitRoute route = new TransitRoute();
        route.setRouteCode(req.routeCode().trim());
        route.setName(req.name().trim());
        route.setOrigin(req.origin());
        route.setDestination(req.destination());
        route.setColorHex(req.colorHex() != null && !req.colorHex().isBlank() ? req.colorHex() : "#0ea5e9");
        route.setHeadwayMinutes(req.headwayMinutes() != null ? req.headwayMinutes() : 12);
        route.setAvgScheduledSpeedKmh(req.avgScheduledSpeedKmh() != null ? req.avgScheduledSpeedKmh() : 22.0);
        route.setActive(true);

        List<double[]> polyline = req.polyline() != null ? new ArrayList<>(req.polyline()) : new ArrayList<>();
        TransitRoute saved = routeRepository.save(route);

        if (req.stopIds() != null && !req.stopIds().isEmpty()) {
            List<TransitStop> orderedStops = new ArrayList<>();
            for (Long stopId : req.stopIds()) {
                TransitStop stop = stopRepository.findById(stopId)
                        .orElseThrow(() -> new IllegalArgumentException("Stop not found: " + stopId));
                orderedStops.add(stop);
            }
            if (polyline.isEmpty()) {
                polyline.addAll(osrmRoutingService.snapStopsToRoads(orderedStops));
            }
            double totalRoadDist = Math.max(500.0, GeoUtils.totalPolylineLengthMeters(polyline));
            int seq = 1;
            for (TransitStop stop : orderedStops) {
                double cumDist = polyline.size() >= 2
                        ? GeoUtils.projectRatioAlongPolyline(polyline, stop.getLatitude(), stop.getLongitude()) * totalRoadDist
                        : 0.0;
                RouteStop rs = new RouteStop();
                rs.setRoute(saved);
                rs.setStop(stop);
                rs.setSequenceOrder(seq++);
                rs.setDistanceFromStartMeters(Math.round(cumDist));
                rs.setScheduledMinutesFromStart((int) Math.round((cumDist / 1000.0) / saved.getAvgScheduledSpeedKmh() * 60.0));
                routeStopRepository.save(rs);
            }
        }

        saved.setPolylineJson(GeoUtils.toPolylineJson(polyline));
        saved = routeRepository.save(saved);
        return toRouteDto(saved, List.of());
    }

    @GetMapping("/stops")
    public List<StopDto> listStops(@RequestParam(required = false) String query) {
        List<TransitStop> stops = (query != null && !query.isBlank())
                ? stopRepository.findByNameContainingIgnoreCaseOrAreaContainingIgnoreCase(query.trim(), query.trim())
                : stopRepository.findAll();
        return stops.stream().map(s -> spatialStopService.toDto(s, null)).toList();
    }

    @GetMapping("/stops/nearby")
    public List<StopDto> nearbyStops(
            @RequestParam double lat,
            @RequestParam double lon,
            @RequestParam(defaultValue = "1200") double radiusMeters
    ) {
        return spatialStopService.findNearbyStops(lat, lon, radiusMeters);
    }

    @PostMapping("/stops")
    public StopDto createStop(@Valid @RequestBody StopCreateRequest req) {
        if (stopRepository.findByStopCode(req.stopCode()).isPresent()) {
            throw new IllegalArgumentException("Stop code already exists: " + req.stopCode());
        }
        TransitStop stop = new TransitStop(
                req.stopCode().trim(),
                req.name().trim(),
                req.area() != null ? req.area().trim() : "Pune",
                req.latitude(),
                req.longitude(),
                req.shelter() == null || req.shelter(),
                req.wheelchairAccessible() == null || req.wheelchairAccessible()
        );
        return spatialStopService.toDto(stopRepository.save(stop), null);
    }

    @GetMapping("/stops/{stopId}/arrivals")
    public List<StopEtaPrediction> getStopArrivals(@PathVariable Long stopId) {
        stopRepository.findById(stopId)
                .orElseThrow(() -> new IllegalArgumentException("Stop not found: " + stopId));
        return etaPredictionService.predictArrivalsAtStop(stopId);
    }

    @GetMapping("/buses")
    public List<BusVehicle> listBuses() {
        return busVehicleRepository.findAll();
    }

    @PostMapping("/buses")
    public BusVehicle registerBus(@Valid @RequestBody BusCreateRequest req) {
        if (busVehicleRepository.findByFleetNumber(req.fleetNumber()).isPresent()) {
            throw new IllegalArgumentException("Fleet number already exists: " + req.fleetNumber());
        }
        BusVehicle bus = new BusVehicle();
        bus.setFleetNumber(req.fleetNumber().trim());
        bus.setRegistrationNumber(req.registrationNumber().trim());
        bus.setDepot(req.depot() != null ? req.depot().trim() : "Swargate Depot");
        bus.setCapacity(req.capacity() != null ? req.capacity() : 52);
        bus.setAcBus(Boolean.TRUE.equals(req.acBus()));
        bus.setElectric(Boolean.TRUE.equals(req.electric()));
        bus.setStatus(VehicleStatus.IN_SERVICE);
        if (req.assignedRouteId() != null) {
            bus.setAssignedRoute(routeRepository.findById(req.assignedRouteId())
                    .orElseThrow(() -> new IllegalArgumentException("Route not found: " + req.assignedRouteId())));
        }
        return busVehicleRepository.save(bus);
    }

    @PutMapping("/buses/{busId}/assign/{routeId}")
    public BusVehicle assignBusToRoute(@PathVariable Long busId, @PathVariable Long routeId) {
        BusVehicle bus = busVehicleRepository.findById(busId)
                .orElseThrow(() -> new IllegalArgumentException("Bus not found: " + busId));
        TransitRoute route = routeRepository.findById(routeId)
                .orElseThrow(() -> new IllegalArgumentException("Route not found: " + routeId));
        bus.setAssignedRoute(route);
        return busVehicleRepository.save(bus);
    }

    @PatchMapping("/buses/{busId}/status")
    public BusVehicle updateBusStatus(@PathVariable Long busId, @RequestBody Map<String, String> body) {
        BusVehicle bus = busVehicleRepository.findById(busId)
                .orElseThrow(() -> new IllegalArgumentException("Bus not found: " + busId));
        VehicleStatus status = VehicleStatus.valueOf(body.getOrDefault("status", "IN_SERVICE"));
        bus.setStatus(status);
        return busVehicleRepository.save(bus);
    }

    private RouteDto toRouteDto(TransitRoute r, List<LiveVehicleState> liveVehicles) {
        List<RouteStopDto> stops = routeStopRepository.findByRouteIdOrderBySequenceOrderAsc(r.getId()).stream()
                .map(rs -> new RouteStopDto(
                        rs.getStop().getId(),
                        rs.getStop().getStopCode(),
                        rs.getStop().getName(),
                        rs.getStop().getArea(),
                        rs.getStop().getLatitude(),
                        rs.getStop().getLongitude(),
                        rs.getSequenceOrder(),
                        rs.getDistanceFromStartMeters(),
                        rs.getScheduledMinutesFromStart()
                ))
                .toList();
        int activeCount = (int) liveVehicles.stream().filter(v -> r.getId().equals(v.routeId())).count();
        return new RouteDto(
                r.getId(),
                r.getRouteCode(),
                r.getName(),
                r.getOrigin(),
                r.getDestination(),
                r.getColorHex(),
                r.getHeadwayMinutes(),
                r.getAvgScheduledSpeedKmh(),
                r.isActive(),
                GeoUtils.parsePolyline(r.getPolylineJson()),
                stops,
                activeCount
        );
    }
}
