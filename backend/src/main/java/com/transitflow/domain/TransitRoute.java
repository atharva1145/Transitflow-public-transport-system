package com.transitflow.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "transit_routes")
public class TransitRoute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String routeCode;

    @Column(nullable = false, length = 140)
    private String name;

    @Column(length = 80)
    private String origin;

    @Column(length = 80)
    private String destination;

    @Column(length = 16)
    private String colorHex = "#0ea5e9";

    private int headwayMinutes = 12;

    private double avgScheduledSpeedKmh = 24.0;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String polylineJson = "[]";

    private boolean active = true;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getRouteCode() {
        return routeCode;
    }

    public void setRouteCode(String routeCode) {
        this.routeCode = routeCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public String getColorHex() {
        return colorHex;
    }

    public void setColorHex(String colorHex) {
        this.colorHex = colorHex;
    }

    public int getHeadwayMinutes() {
        return headwayMinutes;
    }

    public void setHeadwayMinutes(int headwayMinutes) {
        this.headwayMinutes = headwayMinutes;
    }

    public double getAvgScheduledSpeedKmh() {
        return avgScheduledSpeedKmh;
    }

    public void setAvgScheduledSpeedKmh(double avgScheduledSpeedKmh) {
        this.avgScheduledSpeedKmh = avgScheduledSpeedKmh;
    }

    public String getPolylineJson() {
        return polylineJson;
    }

    public void setPolylineJson(String polylineJson) {
        this.polylineJson = polylineJson;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
