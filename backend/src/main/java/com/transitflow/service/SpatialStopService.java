package com.transitflow.service;

import com.transitflow.config.TransitFlowProperties;
import com.transitflow.domain.TransitStop;
import com.transitflow.dto.StopDto;
import com.transitflow.repository.TransitStopRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

@Service
public class SpatialStopService {

    private final TransitStopRepository stopRepository;
    private final TransitFlowProperties properties;

    @PersistenceContext
    private EntityManager entityManager;

    public SpatialStopService(TransitStopRepository stopRepository, TransitFlowProperties properties) {
        this.stopRepository = stopRepository;
        this.properties = properties;
    }

    public List<StopDto> findNearbyStops(double lat, double lon, double radiusMeters) {
        if ("postgis".equalsIgnoreCase(properties.getStorage().getSpatialMode())) {
            try {
                @SuppressWarnings("unchecked")
                List<Object[]> rows = entityManager.createNativeQuery(
                                "SELECT id, stop_code, name, area, latitude, longitude, shelter, wheelchair_accessible, " +
                                        "ST_Distance(COALESCE(location, ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography), " +
                                        "ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography) AS dist " +
                                        "FROM transit_stops " +
                                        "WHERE ST_DWithin(COALESCE(location, ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography), " +
                                        "ST_SetSRID(ST_MakePoint(:lon, :lat), 4326)::geography, :radius) " +
                                        "ORDER BY dist ASC")
                        .setParameter("lat", lat)
                        .setParameter("lon", lon)
                        .setParameter("radius", radiusMeters)
                        .getResultList();

                return rows.stream().map(r -> new StopDto(
                        ((Number) r[0]).longValue(),
                        (String) r[1],
                        (String) r[2],
                        (String) r[3],
                        ((Number) r[4]).doubleValue(),
                        ((Number) r[5]).doubleValue(),
                        (Boolean) r[6],
                        (Boolean) r[7],
                        ((Number) r[8]).doubleValue()
                )).toList();
            } catch (Exception ignored) {
                // Fall back to Haversine if PostGIS extension is not active
            }
        }

        return stopRepository.findAll().stream()
                .map(s -> toDto(s, GeoUtils.haversineMeters(lat, lon, s.getLatitude(), s.getLongitude())))
                .filter(dto -> dto.distanceMeters() <= radiusMeters)
                .sorted(Comparator.comparingDouble(StopDto::distanceMeters))
                .toList();
    }

    public StopDto toDto(TransitStop stop, Double distanceMeters) {
        return new StopDto(
                stop.getId(),
                stop.getStopCode(),
                stop.getName(),
                stop.getArea(),
                stop.getLatitude(),
                stop.getLongitude(),
                stop.isShelter(),
                stop.isWheelchairAccessible(),
                distanceMeters
        );
    }
}
