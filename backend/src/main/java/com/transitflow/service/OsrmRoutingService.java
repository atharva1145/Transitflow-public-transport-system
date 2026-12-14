package com.transitflow.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.transitflow.domain.TransitStop;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class OsrmRoutingService {

    private final ObjectMapper objectMapper;
    private final Map<String, List<double[]>> precomputedShapes;
    private final RestClient restClient;

    public OsrmRoutingService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.precomputedShapes = loadPrecomputedShapes(objectMapper);
        this.restClient = RestClient.builder()
                .baseUrl("https://router.project-osrm.org")
                .build();
    }

    public List<double[]> getSeededOrOsrmShape(String routeCode, List<TransitStop> stops) {
        List<double[]> cached = precomputedShapes.get(routeCode);
        if (cached != null && cached.size() >= 2) {
            return cached;
        }
        return stops.stream()
                .map(s -> new double[]{s.getLatitude(), s.getLongitude()})
                .toList();
    }

    public List<double[]> snapStopsToRoads(List<TransitStop> stops) {
        if (stops == null || stops.size() < 2) {
            return List.of();
        }
        try {
            String coords = stops.stream()
                    .map(s -> s.getLongitude() + "," + s.getLatitude())
                    .collect(Collectors.joining(";"));
            String body = restClient.get()
                    .uri("/route/v1/driving/{coords}?overview=simplified&geometries=geojson", coords)
                    .retrieve()
                    .body(String.class);
            JsonNode root = objectMapper.readTree(body);
            JsonNode coordinates = root.path("routes").path(0).path("geometry").path("coordinates");
            if (coordinates.isArray() && coordinates.size() >= 2) {
                List<double[]> result = new ArrayList<>();
                for (JsonNode pt : coordinates) {
                    result.add(new double[]{pt.get(1).asDouble(), pt.get(0).asDouble()});
                }
                return result;
            }
        } catch (Exception ignored) {
            // Fall back to stop-to-stop polyline if OSRM is unreachable
        }
        return stops.stream()
                .map(s -> new double[]{s.getLatitude(), s.getLongitude()})
                .toList();
    }

    private Map<String, List<double[]>> loadPrecomputedShapes(ObjectMapper mapper) {
        try {
            ClassPathResource resource = new ClassPathResource("pune-route-shapes.json");
            if (!resource.exists()) {
                return Collections.emptyMap();
            }
            try (InputStream is = resource.getInputStream()) {
                return mapper.readValue(is, new TypeReference<>() {
                });
            }
        } catch (Exception ex) {
            return Collections.emptyMap();
        }
    }
}
