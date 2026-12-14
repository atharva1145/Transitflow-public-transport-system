package com.transitflow.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.transitflow.dto.LiveVehicleState;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Component
@ConditionalOnProperty(name = "transitflow.storage.live-store", havingValue = "redis")
public class RedisLiveVehicleStore implements LiveVehicleStore {

    private static final String KEY_PREFIX = "transitflow:vehicle:";
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisLiveVehicleStore(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void save(LiveVehicleState state) {
        try {
            String json = objectMapper.writeValueAsString(state);
            redisTemplate.opsForValue().set(KEY_PREFIX + state.vehicleId(), json, Duration.ofMinutes(15));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize vehicle state for Redis", ex);
        }
    }

    @Override
    public Optional<LiveVehicleState> findByVehicleId(Long vehicleId) {
        String json = redisTemplate.opsForValue().get(KEY_PREFIX + vehicleId);
        if (json == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, LiveVehicleState.class));
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    @Override
    public List<LiveVehicleState> findAll() {
        Set<String> keys = redisTemplate.keys(KEY_PREFIX + "*");
        if (keys == null || keys.isEmpty()) {
            return List.of();
        }
        List<String> values = redisTemplate.opsForValue().multiGet(keys);
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .filter(v -> v != null && !v.isBlank())
                .map(v -> {
                    try {
                        return objectMapper.readValue(v, LiveVehicleState.class);
                    } catch (Exception ex) {
                        return null;
                    }
                })
                .filter(v -> v != null)
                .sorted(Comparator.comparing(LiveVehicleState::fleetNumber))
                .toList();
    }

    @Override
    public List<LiveVehicleState> findByRouteId(Long routeId) {
        return findAll().stream()
                .filter(v -> routeId.equals(v.routeId()))
                .toList();
    }
}
