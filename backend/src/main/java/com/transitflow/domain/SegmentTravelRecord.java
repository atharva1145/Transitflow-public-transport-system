package com.transitflow.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "segment_travel_records", indexes = {
        @Index(name = "idx_seg_route_stops_hour", columnList = "route_id,from_stop_id,to_stop_id,hour_of_day")
})
public class SegmentTravelRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "route_id", nullable = false)
    private Long routeId;

    @Column(name = "from_stop_id", nullable = false)
    private Long fromStopId;

    @Column(name = "to_stop_id", nullable = false)
    private Long toStopId;

    @Column(name = "hour_of_day", nullable = false)
    private int hourOfDay;

    private boolean weekend;

    private double actualTravelSeconds;

    private double scheduledTravelSeconds;

    private double averageSpeedKmh;

    @Column(nullable = false)
    private Instant recordedAt = Instant.now();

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

    public Long getFromStopId() {
        return fromStopId;
    }

    public void setFromStopId(Long fromStopId) {
        this.fromStopId = fromStopId;
    }

    public Long getToStopId() {
        return toStopId;
    }

    public void setToStopId(Long toStopId) {
        this.toStopId = toStopId;
    }

    public int getHourOfDay() {
        return hourOfDay;
    }

    public void setHourOfDay(int hourOfDay) {
        this.hourOfDay = hourOfDay;
    }

    public boolean isWeekend() {
        return weekend;
    }

    public void setWeekend(boolean weekend) {
        this.weekend = weekend;
    }

    public double getActualTravelSeconds() {
        return actualTravelSeconds;
    }

    public void setActualTravelSeconds(double actualTravelSeconds) {
        this.actualTravelSeconds = actualTravelSeconds;
    }

    public double getScheduledTravelSeconds() {
        return scheduledTravelSeconds;
    }

    public void setScheduledTravelSeconds(double scheduledTravelSeconds) {
        this.scheduledTravelSeconds = scheduledTravelSeconds;
    }

    public double getAverageSpeedKmh() {
        return averageSpeedKmh;
    }

    public void setAverageSpeedKmh(double averageSpeedKmh) {
        this.averageSpeedKmh = averageSpeedKmh;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public void setRecordedAt(Instant recordedAt) {
        this.recordedAt = recordedAt;
    }
}
