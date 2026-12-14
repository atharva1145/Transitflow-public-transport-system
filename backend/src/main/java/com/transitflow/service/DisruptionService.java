package com.transitflow.service;

import com.transitflow.domain.BusVehicle;
import com.transitflow.domain.DisruptionEvent;
import com.transitflow.domain.DisruptionSeverity;
import com.transitflow.domain.VehicleStatus;
import com.transitflow.dto.DisruptionCreateRequest;
import com.transitflow.repository.BusVehicleRepository;
import com.transitflow.repository.DisruptionEventRepository;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class DisruptionService {

    private final DisruptionEventRepository disruptionRepository;
    private final BusVehicleRepository busVehicleRepository;
    private final NotificationService notificationService;
    private final SimpMessagingTemplate messagingTemplate;

    public DisruptionService(
            DisruptionEventRepository disruptionRepository,
            BusVehicleRepository busVehicleRepository,
            NotificationService notificationService,
            SimpMessagingTemplate messagingTemplate
    ) {
        this.disruptionRepository = disruptionRepository;
        this.busVehicleRepository = busVehicleRepository;
        this.notificationService = notificationService;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional
    public DisruptionEvent reportDisruption(DisruptionCreateRequest request, boolean autoDetected) {
        DisruptionEvent event = new DisruptionEvent();
        event.setRouteId(request.routeId());
        event.setStopId(request.stopId());
        event.setVehicleId(request.vehicleId());
        event.setType(request.type());
        event.setSeverity(request.severity());
        event.setTitle(request.title());
        event.setDescription(request.description());
        event.setDelayPenaltySeconds(request.delayPenaltySeconds() != null
                ? request.delayPenaltySeconds()
                : defaultPenaltyForSeverity(request.severity()));
        event.setAutoDetected(autoDetected);
        event.setReportedBy(request.reportedBy() != null && !request.reportedBy().isBlank()
                ? request.reportedBy()
                : (autoDetected ? "ANOMALY_DETECTOR" : "OPERATOR"));
        event.setActive(true);
        event.setCreatedAt(Instant.now());

        DisruptionEvent saved = disruptionRepository.save(event);

        if (request.vehicleId() != null && request.type().name().equals("BREAKDOWN")) {
            busVehicleRepository.findById(request.vehicleId()).ifPresent(bus -> {
                bus.setStatus(VehicleStatus.BREAKDOWN);
                busVehicleRepository.save(bus);
            });
        }

        messagingTemplate.convertAndSend("/topic/alerts", saved);
        notificationService.emitNotification(
                null,
                saved.getRouteId(),
                saved.getStopId(),
                saved.getVehicleId(),
                "Service Disruption: " + saved.getTitle(),
                saved.getDescription() != null ? saved.getDescription() : saved.getType().name(),
                saved.getSeverity().name(),
                "DISRUPTION"
        );
        return saved;
    }

    @Transactional
    public DisruptionEvent resolveDisruption(Long id) {
        DisruptionEvent event = disruptionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Disruption not found: " + id));
        event.setActive(false);
        event.setResolvedAt(Instant.now());
        DisruptionEvent saved = disruptionRepository.save(event);

        if (saved.getVehicleId() != null) {
            busVehicleRepository.findById(saved.getVehicleId()).ifPresent(bus -> {
                if (bus.getStatus() == VehicleStatus.BREAKDOWN) {
                    bus.setStatus(VehicleStatus.IN_SERVICE);
                    busVehicleRepository.save(bus);
                }
            });
        }

        messagingTemplate.convertAndSend("/topic/alerts", saved);
        notificationService.emitNotification(
                null,
                saved.getRouteId(),
                saved.getStopId(),
                saved.getVehicleId(),
                "Resolved: " + saved.getTitle(),
                "Normal transit operations resuming on affected corridor.",
                "INFO",
                "DISRUPTION"
        );
        return saved;
    }

    public List<DisruptionEvent> getActiveDisruptions() {
        return disruptionRepository.findByActiveTrueOrderByCreatedAtDesc();
    }

    public List<DisruptionEvent> getAllDisruptions() {
        return disruptionRepository.findAllByOrderByCreatedAtDesc();
    }

    private int defaultPenaltyForSeverity(DisruptionSeverity severity) {
        return switch (severity) {
            case CRITICAL -> 600;
            case HIGH -> 360;
            case MEDIUM -> 210;
            case LOW -> 90;
        };
    }
}
