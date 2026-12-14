package com.transitflow.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "disruption_events")
public class DisruptionEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long routeId;

    private Long stopId;

    private Long vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private DisruptionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DisruptionSeverity severity;

    @Column(nullable = false, length = 140)
    private String title;

    @Column(length = 600)
    private String description;

    private int delayPenaltySeconds = 180;

    private boolean autoDetected;

    private boolean active = true;

    @Column(length = 80)
    private String reportedBy = "SYSTEM";

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant resolvedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getRouteId() {
        return routeId;
    }

    public void setRouteId(Long routeId) {
        this.routeId = routeId;
    }

    public Long getStopId() {
        return stopId;
    }

    public void setStopId(Long stopId) {
        this.stopId = stopId;
    }

    public Long getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(Long vehicleId) {
        this.vehicleId = vehicleId;
    }

    public DisruptionType getType() {
        return type;
    }

    public void setType(DisruptionType type) {
        this.type = type;
    }

    public DisruptionSeverity getSeverity() {
        return severity;
    }

    public void setSeverity(DisruptionSeverity severity) {
        this.severity = severity;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public int getDelayPenaltySeconds() {
        return delayPenaltySeconds;
    }

    public void setDelayPenaltySeconds(int delayPenaltySeconds) {
        this.delayPenaltySeconds = delayPenaltySeconds;
    }

    public boolean isAutoDetected() {
        return autoDetected;
    }

    public void setAutoDetected(boolean autoDetected) {
        this.autoDetected = autoDetected;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getReportedBy() {
        return reportedBy;
    }

    public void setReportedBy(String reportedBy) {
        this.reportedBy = reportedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public void setResolvedAt(Instant resolvedAt) {
        this.resolvedAt = resolvedAt;
    }
}
