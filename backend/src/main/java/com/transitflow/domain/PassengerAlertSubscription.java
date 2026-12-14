package com.transitflow.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "passenger_alert_subscriptions")
public class PassengerAlertSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String passengerName;

    @Column(nullable = false, length = 24)
    private String channel = "WEB_PUSH";

    private Long routeId;

    private Long stopId;

    private int notifyMinutesBefore = 5;

    private boolean notifyOnDelay = true;

    private boolean notifyOnOvercrowding = true;

    private boolean active = true;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getPassengerName() {
        return passengerName;
    }

    public void setPassengerName(String passengerName) {
        this.passengerName = passengerName;
    }

    public String getChannel() {
        return channel;
    }

    public void setChannel(String channel) {
        this.channel = channel;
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

    public int getNotifyMinutesBefore() {
        return notifyMinutesBefore;
    }

    public void setNotifyMinutesBefore(int notifyMinutesBefore) {
        this.notifyMinutesBefore = notifyMinutesBefore;
    }

    public boolean isNotifyOnDelay() {
        return notifyOnDelay;
    }

    public void setNotifyOnDelay(boolean notifyOnDelay) {
        this.notifyOnDelay = notifyOnDelay;
    }

    public boolean isNotifyOnOvercrowding() {
        return notifyOnOvercrowding;
    }

    public void setNotifyOnOvercrowding(boolean notifyOnOvercrowding) {
        this.notifyOnOvercrowding = notifyOnOvercrowding;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
