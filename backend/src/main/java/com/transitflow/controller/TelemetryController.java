package com.transitflow.controller;

import com.transitflow.dto.GpsIngestRequest;
import com.transitflow.dto.LiveVehicleState;
import com.transitflow.dto.StopEtaPrediction;
import com.transitflow.service.EtaPredictionService;
import com.transitflow.service.GtfsRtService;
import com.transitflow.service.LiveVehicleStore;
import com.transitflow.service.TelemetryIngestionService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class TelemetryController {

    private final LiveVehicleStore liveVehicleStore;
    private final TelemetryIngestionService ingestionService;
    private final EtaPredictionService etaPredictionService;
    private final GtfsRtService gtfsRtService;

    public TelemetryController(
            LiveVehicleStore liveVehicleStore,
            TelemetryIngestionService ingestionService,
            EtaPredictionService etaPredictionService,
            GtfsRtService gtfsRtService
    ) {
        this.liveVehicleStore = liveVehicleStore;
        this.ingestionService = ingestionService;
        this.etaPredictionService = etaPredictionService;
        this.gtfsRtService = gtfsRtService;
    }

    @GetMapping("/telemetry/live")
    public List<LiveVehicleState> getLiveVehicles(@RequestParam(required = false) Long routeId) {
        return routeId != null
                ? liveVehicleStore.findByRouteId(routeId)
                : liveVehicleStore.findAll();
    }

    @GetMapping("/telemetry/vehicles/{vehicleId}/eta")
    public List<StopEtaPrediction> getVehicleUpcomingEtas(@PathVariable Long vehicleId) {
        return etaPredictionService.predictUpcomingStopsForVehicle(vehicleId);
    }

    @PostMapping("/telemetry/gps")
    public LiveVehicleState ingestGps(@Valid @RequestBody GpsIngestRequest request) {
        return ingestionService.ingestGps(request, null, null);
    }

    @GetMapping("/gtfs-rt/vehicle-positions")
    public Map<String, Object> gtfsRealtimeFeed() {
        List<LiveVehicleState> vehicles = liveVehicleStore.findAll();
        List<Map<String, Object>> entities = vehicles.stream().map(v -> Map.<String, Object>of(
                "id", v.fleetNumber(),
                "vehicle", Map.of(
                        "vehicle", Map.of("id", v.fleetNumber(), "label", v.registrationNumber()),
                        "trip", Map.of("routeId", v.routeCode()),
                        "position", Map.of(
                                "latitude", v.latitude(),
                                "longitude", v.longitude(),
                                "bearing", v.heading(),
                                "speed", Math.round((v.speedKmh() / 3.6) * 100.0) / 100.0
                        ),
                        "occupancyStatus", v.occupancyLevel().name(),
                        "timestamp", v.timestamp().getEpochSecond()
                )
        )).toList();

        return Map.of(
                "header", Map.of(
                        "gtfsRealtimeVersion", "2.0",
                        "incrementality", "FULL_DATASET",
                        "timestamp", Instant.now().getEpochSecond()
                ),
                "entity", entities
        );
    }

    @GetMapping(value = "/gtfs-rt/vehicle-positions.pb", produces = "application/x-protobuf")
    public ResponseEntity<byte[]> gtfsRealtimeProtobuf() {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/x-protobuf"))
                .body(gtfsRtService.buildVehiclePositionsProtobuf());
    }

    @PostMapping(value = "/gtfs-rt/ingest-pb", consumes = {"application/x-protobuf", MediaType.APPLICATION_OCTET_STREAM_VALUE})
    public Map<String, Object> ingestProtobuf(@RequestBody byte[] pbBytes) throws Exception {
        List<LiveVehicleState> updated = gtfsRtService.ingestProtobufBytes(pbBytes);
        return Map.of("ingestedVehicles", updated.size());
    }
}
