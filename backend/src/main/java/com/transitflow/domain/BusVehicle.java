package com.transitflow.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "bus_vehicles")
public class BusVehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 32)
    private String fleetNumber;

    @Column(nullable = false, unique = true, length = 32)
    private String registrationNumber;

    @Column(length = 80)
    private String depot;

    private int capacity = 52;

    private boolean acBus;

    private boolean electric;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private VehicleStatus status = VehicleStatus.IN_SERVICE;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "assigned_route_id")
    private TransitRoute assignedRoute;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFleetNumber() {
        return fleetNumber;
    }

    public void setFleetNumber(String fleetNumber) {
        this.fleetNumber = fleetNumber;
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public void setRegistrationNumber(String registrationNumber) {
        this.registrationNumber = registrationNumber;
    }

    public String getDepot() {
        return depot;
    }

    public void setDepot(String depot) {
        this.depot = depot;
    }

    public int getCapacity() {
        return capacity;
    }

    public void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    public boolean isAcBus() {
        return acBus;
    }

    public void setAcBus(boolean acBus) {
        this.acBus = acBus;
    }

    public boolean isElectric() {
        return electric;
    }

    public void setElectric(boolean electric) {
        this.electric = electric;
    }

    public VehicleStatus getStatus() {
        return status;
    }

    public void setStatus(VehicleStatus status) {
        this.status = status;
    }

    public TransitRoute getAssignedRoute() {
        return assignedRoute;
    }

    public void setAssignedRoute(TransitRoute assignedRoute) {
        this.assignedRoute = assignedRoute;
    }
}
