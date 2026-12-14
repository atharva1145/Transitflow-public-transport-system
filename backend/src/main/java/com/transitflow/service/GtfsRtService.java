package com.transitflow.service;

import com.google.transit.realtime.GtfsRealtime.*;
import com.transitflow.domain.OccupancyLevel;
import com.transitflow.dto.GpsIngestRequest;
import com.transitflow.dto.LiveVehicleState;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class GtfsRtService {

    private final LiveVehicleStore liveVehicleStore;
    private final TelemetryIngestionService ingestionService;

    @Value("${transitflow.gtfs-rt.feed-url:}")
    private String configuredFeedUrl;

    public GtfsRtService(LiveVehicleStore liveVehicleStore, TelemetryIngestionService ingestionService) {
        this.liveVehicleStore = liveVehicleStore;
        this.ingestionService = ingestionService;
    }

    public byte[] buildVehiclePositionsProtobuf() {
        FeedMessage.Builder feed = FeedMessage.newBuilder();
        feed.setHeader(FeedHeader.newBuilder()
                .setGtfsRealtimeVersion("2.0")
                .setIncrementality(FeedHeader.Incrementality.FULL_DATASET)
                .setTimestamp(Instant.now().getEpochSecond())
                .build());

        for (LiveVehicleState v : liveVehicleStore.findAll()) {
            VehiclePosition.OccupancyStatus occ = switch (v.occupancyLevel()) {
                case LOW -> VehiclePosition.OccupancyStatus.MANY_SEATS_AVAILABLE;
                case MEDIUM -> VehiclePosition.OccupancyStatus.FEW_SEATS_AVAILABLE;
                case HIGH -> VehiclePosition.OccupancyStatus.STANDING_ROOM_ONLY;
                case OVERCROWDED -> VehiclePosition.OccupancyStatus.CRUSHED_STANDING_ROOM_ONLY;
            };

            VehiclePosition.Builder vp = VehiclePosition.newBuilder()
                    .setVehicle(VehicleDescriptor.newBuilder()
                            .setId(v.fleetNumber())
                            .setLabel(v.registrationNumber())
                            .build())
                    .setPosition(Position.newBuilder()
                            .setLatitude((float) v.latitude())
                            .setLongitude((float) v.longitude())
                            .setBearing((float) v.heading())
                            .setSpeed((float) (v.speedKmh() / 3.6))
                            .build())
                    .setOccupancyStatus(occ)
                    .setTimestamp(v.timestamp().getEpochSecond());

            if (v.routeCode() != null) {
                vp.setTrip(TripDescriptor.newBuilder()
                        .setRouteId(v.routeCode())
                        .build());
            }

            feed.addEntity(FeedEntity.newBuilder()
                    .setId(v.fleetNumber())
                    .setVehicle(vp.build())
                    .build());
        }
        return feed.build().toByteArray();
    }

    public List<LiveVehicleState> ingestProtobufBytes(byte[] pbBytes) throws Exception {
        FeedMessage feed = FeedMessage.parseFrom(pbBytes);
        List<LiveVehicleState> updated = new ArrayList<>();
        for (FeedEntity entity : feed.getEntityList()) {
            if (!entity.hasVehicle()) {
                continue;
            }
            VehiclePosition vp = entity.getVehicle();
            if (!vp.hasPosition()) {
                continue;
            }
            String fleetNumber = vp.hasVehicle() && !vp.getVehicle().getId().isBlank()
                    ? vp.getVehicle().getId()
                    : entity.getId();
            if (fleetNumber == null || fleetNumber.isBlank()) {
                continue;
            }
            double speedKmh = vp.getPosition().hasSpeed() ? vp.getPosition().getSpeed() * 3.6 : 20.0;
            double heading = vp.getPosition().hasBearing() ? vp.getPosition().getBearing() : 0.0;
            int occPct = mapOccupancyToPercent(vp.getOccupancyStatus());
            Instant ts = vp.hasTimestamp() ? Instant.ofEpochSecond(vp.getTimestamp()) : Instant.now();

            try {
                LiveVehicleState state = ingestionService.ingestGps(
                        new GpsIngestRequest(
                                null,
                                fleetNumber,
                                null,
                                (double) vp.getPosition().getLatitude(),
                                (double) vp.getPosition().getLongitude(),
                                speedKmh,
                                heading,
                                occPct,
                                null,
                                ts
                        ),
                        null,
                        null
                );
                updated.add(state);
            } catch (IllegalArgumentException ignored) {
                // Skip unknown fleet IDs from external feeds cleanly
            }
        }
        return updated;
    }

    public int pollFeedUrl(String url) throws Exception {
        try (InputStream is = URI.create(url).toURL().openStream()) {
            byte[] bytes = is.readAllBytes();
            return ingestProtobufBytes(bytes).size();
        }
    }

    @Scheduled(fixedDelayString = "${transitflow.gtfs-rt.poll-ms:30000}", initialDelay = 20000)
    public void scheduledFeedPoll() {
        if (configuredFeedUrl == null || configuredFeedUrl.isBlank()) {
            return;
        }
        try {
            pollFeedUrl(configuredFeedUrl);
        } catch (Exception ignored) {
            // External GTFS-RT feed might be temporarily unreachable
        }
    }

    private int mapOccupancyToPercent(VehiclePosition.OccupancyStatus status) {
        if (status == null) {
            return 45;
        }
        return switch (status) {
            case EMPTY, MANY_SEATS_AVAILABLE -> 25;
            case FEW_SEATS_AVAILABLE -> 52;
            case STANDING_ROOM_ONLY -> 76;
            case CRUSHED_STANDING_ROOM_ONLY, FULL -> 92;
            default -> 45;
        };
    }
}
