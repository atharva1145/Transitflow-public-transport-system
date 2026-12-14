package com.transitflow.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "route_stops", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"route_id", "sequence_order"})
})
public class RouteStop {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "route_id")
    private TransitRoute route;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "stop_id")
    private TransitStop stop;

    @Column(name = "sequence_order", nullable = false)
    private int sequenceOrder;

    private double distanceFromStartMeters;

    private int scheduledMinutesFromStart;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public TransitRoute getRoute() {
        return route;
    }

    public void setRoute(TransitRoute route) {
        this.route = route;
    }

    public TransitStop getStop() {
        return stop;
    }

    public void setStop(TransitStop stop) {
        this.stop = stop;
    }

    public int getSequenceOrder() {
        return sequenceOrder;
    }

    public void setSequenceOrder(int sequenceOrder) {
        this.sequenceOrder = sequenceOrder;
    }

    public double getDistanceFromStartMeters() {
        return distanceFromStartMeters;
    }

    public void setDistanceFromStartMeters(double distanceFromStartMeters) {
        this.distanceFromStartMeters = distanceFromStartMeters;
    }

    public int getScheduledMinutesFromStart() {
        return scheduledMinutesFromStart;
    }

    public void setScheduledMinutesFromStart(int scheduledMinutesFromStart) {
        this.scheduledMinutesFromStart = scheduledMinutesFromStart;
    }
}
