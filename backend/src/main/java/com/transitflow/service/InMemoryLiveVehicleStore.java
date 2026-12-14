package com.transitflow.service;

import com.transitflow.dto.LiveVehicleState;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Component
@ConditionalOnProperty(name = "transitflow.storage.live-store", havingValue = "memory", matchIfMissing = true)
public class InMemoryLiveVehicleStore implements LiveVehicleStore {

    private final Map<Long, LiveVehicleState> cache = new ConcurrentHashMap<>();

    @Override
    public void save(LiveVehicleState state) {
        cache.put(state.vehicleId(), state);
    }

    @Override
    public Optional<LiveVehicleState> findByVehicleId(Long vehicleId) {
        return Optional.ofNullable(cache.get(vehicleId));
    }

    @Override
    public List<LiveVehicleState> findAll() {
        return cache.values().stream()
                .sorted(Comparator.comparing(LiveVehicleState::fleetNumber))
                .toList();
    }

    @Override
    public List<LiveVehicleState> findByRouteId(Long routeId) {
        return cache.values().stream()
                .filter(v -> routeId.equals(v.routeId()))
                .sorted(Comparator.comparing(LiveVehicleState::fleetNumber))
                .toList();
    }
}
