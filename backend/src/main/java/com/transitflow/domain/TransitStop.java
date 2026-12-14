package com.transitflow.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "transit_stops")
public class TransitStop {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String stopCode;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 80)
    private String area;

    @Column(nullable = false)
    private double latitude;

    @Column(nullable = false)
    private double longitude;

    private boolean shelter = true;

    private boolean wheelchairAccessible = true;

    public TransitStop() {
    }

    public TransitStop(String stopCode, String name, String area, double latitude, double longitude, boolean shelter, boolean wheelchairAccessible) {
        this.stopCode = stopCode;
        this.name = name;
        this.area = area;
        this.latitude = latitude;
        this.longitude = longitude;
        this.shelter = shelter;
        this.wheelchairAccessible = wheelchairAccessible;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getStopCode() {
        return stopCode;
    }

    public void setStopCode(String stopCode) {
        this.stopCode = stopCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getArea() {
        return area;
    }

    public void setArea(String area) {
        this.area = area;
    }

    public double getLatitude() {
        return latitude;
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }

    public boolean isShelter() {
        return shelter;
    }

    public void setShelter(boolean shelter) {
        this.shelter = shelter;
    }

    public boolean isWheelchairAccessible() {
        return wheelchairAccessible;
    }

    public void setWheelchairAccessible(boolean wheelchairAccessible) {
        this.wheelchairAccessible = wheelchairAccessible;
    }
}
