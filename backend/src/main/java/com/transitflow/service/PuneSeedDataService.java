package com.transitflow.service;

import com.transitflow.domain.*;
import com.transitflow.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Component
public class PuneSeedDataService implements CommandLineRunner {

    private final TransitStopRepository stopRepository;
    private final TransitRouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;
    private final BusVehicleRepository busVehicleRepository;
    private final SegmentTravelRecordRepository segmentRecordRepository;
    private final DisruptionEventRepository disruptionRepository;
    private final PassengerAlertSubscriptionRepository subscriptionRepository;
    private final VehicleSimulatorService simulatorService;
    private final OsrmRoutingService osrmRoutingService;

    public PuneSeedDataService(
            TransitStopRepository stopRepository,
            TransitRouteRepository routeRepository,
            RouteStopRepository routeStopRepository,
            BusVehicleRepository busVehicleRepository,
            SegmentTravelRecordRepository segmentRecordRepository,
            DisruptionEventRepository disruptionRepository,
            PassengerAlertSubscriptionRepository subscriptionRepository,
            VehicleSimulatorService simulatorService,
            OsrmRoutingService osrmRoutingService
    ) {
        this.stopRepository = stopRepository;
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
        this.busVehicleRepository = busVehicleRepository;
        this.segmentRecordRepository = segmentRecordRepository;
        this.disruptionRepository = disruptionRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.simulatorService = simulatorService;
        this.osrmRoutingService = osrmRoutingService;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (routeRepository.count() > 0) {
            return;
        }

        Map<String, TransitStop> stops = new LinkedHashMap<>();
        registerStops(stops);

        List<TransitRoute> routes = new ArrayList<>();
        routes.add(createRoute("103", "Katraj - Swargate - Shivajinagar", "Katraj Depot", "Shivajinagar",
                "#0ea5e9", 8, 21.0,
                List.of("KTJ", "BVP", "BLJ", "PDM", "SWG", "TLK", "DEC", "FCR", "SHV"), stops));

        routes.add(createRoute("2", "Swargate - Pune Station - Shivajinagar", "Swargate", "Shivajinagar",
                "#10b981", 10, 19.5,
                List.of("SWG", "MND", "CMP", "PST", "SSN", "SML", "SHV"), stops));

        routes.add(createRoute("114", "Swargate - Hadapsar - Kharadi", "Swargate", "Kharadi IT Park",
                "#f59e0b", 12, 23.0,
                List.of("SWG", "SLV", "PLG", "FTM", "MGP", "HDP", "MNDW", "KHR"), stops));

        routes.add(createRoute("205", "Kothrud - Deccan - Viman Nagar", "Kothrud Depot", "Viman Nagar",
                "#8b5cf6", 12, 22.0,
                List.of("KTD", "VNZ", "KRV", "NLS", "DEC", "PMC", "PST", "KPK", "VMN"), stops));

        routes.add(createRoute("115", "Swargate - University - Hinjawadi", "Swargate", "Hinjawadi Phase 1",
                "#ec4899", 15, 25.0,
                List.of("SWG", "DEC", "SHV", "UNI", "AND", "BNR", "BLW", "WKD", "HNJ"), stops));

        routes.add(createRoute("43", "Nigdi - Pimpri - Shivajinagar", "Nigdi Bhakti-Shakti", "Shivajinagar",
                "#ef4444", 10, 26.0,
                List.of("NGD", "AKR", "PMP", "KSR", "DPD", "KHD", "WKDW", "SHV"), stops));

        routes.add(createRoute("158", "Pune Station - Viman Nagar - Kharadi", "Pune Station CBS", "Kharadi IT Park",
                "#14b8a6", 14, 24.0,
                List.of("PST", "BND", "YRW", "RMW", "VMN", "CHN", "KHR"), stops));

        routes.add(createRoute("50", "Sinhagad Road - Swargate - Pune Station", "Vadgaon Budruk", "Pune Station CBS",
                "#f97316", 11, 20.5,
                List.of("VDG", "HNG", "RJB", "DND", "SWG", "PST"), stops));

        seedFleet(routes);
        seedHistoricalTravelPatterns(routes);
        seedInitialDisruptionsAndAlerts(routes, stops);

        // Run one immediate simulator tick so live map has positions immediately on boot
        simulatorService.tick();
    }

    private void registerStops(Map<String, TransitStop> stops) {
        Object[][] data = {
                {"KTJ", "Katraj Bus Depot", "Katraj", 18.4553, 73.8592},
                {"BVP", "Bharati Vidyapeeth Gate", "Katraj", 18.4589, 73.8576},
                {"BLJ", "Balajinagar Chowk", "Dhankawadi", 18.4702, 73.8580},
                {"PDM", "Padmavati Corner", "Sahakarnagar", 18.4818, 73.8581},
                {"SWG", "Swargate PMPML Hub", "Swargate", 18.4990, 73.8583},
                {"TLK", "Tilak Road / SP College", "Sadashiv Peth", 18.5085, 73.8505},
                {"DEC", "Deccan Gymkhana", "Deccan", 18.5184, 73.8406},
                {"FCR", "Fergusson College Road", "Shivajinagar", 18.5245, 73.8415},
                {"SHV", "Shivajinagar Bus Stand", "Shivajinagar", 18.5342, 73.8483},
                {"MND", "Mahatma Phule Mandai", "Shukrawar Peth", 18.5105, 73.8560},
                {"CMP", "MG Road / Camp", "Camp", 18.5146, 73.8780},
                {"PST", "Pune Station CBS", "Pune Station", 18.5196, 73.8554},
                {"SSN", "Sassoon Hospital", "Pune Station", 18.5236, 73.8594},
                {"SML", "Sancheti / Shimla Office", "Shivajinagar", 18.5305, 73.8510},
                {"SLV", "Seven Loves Chowk", "Gultekdi", 18.5022, 73.8686},
                {"PLG", "Pulgate Bus Stand", "Camp", 18.5078, 73.8805},
                {"FTM", "Fatima Nagar", "Wanowrie", 18.5051, 73.9024},
                {"MGP", "Magarpatta Corner", "Hadapsar", 18.5030, 73.9245},
                {"HDP", "Hadapsar Gadital", "Hadapsar", 18.5003, 73.9392},
                {"MNDW", "Mundhwa Bypass", "Mundhwa", 18.5275, 73.9410},
                {"KHR", "Kharadi EON IT Park", "Kharadi", 18.5522, 73.9436},
                {"KTD", "Kothrud Depot", "Kothrud", 18.5090, 73.8150},
                {"VNZ", "Vanaz Corner", "Kothrud", 18.5096, 73.8065},
                {"KRV", "Karve Statue", "Kothrud", 18.5082, 73.8225},
                {"NLS", "Nal Stop Metro", "Erandwane", 18.5106, 73.8336},
                {"PMC", "PMC Corporation", "Shivajinagar", 18.5232, 73.8530},
                {"KPK", "Koregaon Park North", "Koregaon Park", 18.5377, 73.8930},
                {"VMN", "Viman Nagar Chowk", "Viman Nagar", 18.5600, 73.9100},
                {"UNI", "Pune University Gate", "Ganeshkhind", 18.5526, 73.8260},
                {"AND", "Aundh Parihar Chowk", "Aundh", 18.5619, 73.8102},
                {"BNR", "Baner Phata", "Baner", 18.5600, 73.7903},
                {"BLW", "Balewadi Phata", "Balewadi", 18.5750, 73.7765},
                {"WKD", "Wakad Bridge", "Wakad", 18.5993, 73.7625},
                {"HNJ", "Hinjawadi Phase 1", "Hinjawadi", 18.5936, 73.7380},
                {"NGD", "Nigdi Bhakti-Shakti", "Nigdi", 18.6658, 73.7654},
                {"AKR", "Akurdi Chowk", "Akurdi", 18.6470, 73.7775},
                {"PMP", "Pimpri Chinchwad", "Pimpri", 18.6279, 73.8009},
                {"KSR", "Kasarwadi", "Kasarwadi", 18.6040, 73.8220},
                {"DPD", "Dapodi Bridge", "Dapodi", 18.5828, 73.8330},
                {"KHD", "Khadki Bazaar", "Khadki", 18.5635, 73.8415},
                {"WKDW", "Wakdewadi Stand", "Wakdewadi", 18.5450, 73.8495},
                {"BND", "Bund Garden", "Sangamwadi", 18.5390, 73.8820},
                {"YRW", "Yerwada Gunjan", "Yerwada", 18.5508, 73.8898},
                {"RMW", "Ramwadi Junction", "Wadgaon Sheri", 18.5565, 73.9025},
                {"CHN", "Chandan Nagar", "Chandan Nagar", 18.5560, 73.9295},
                {"VDG", "Vadgaon Budruk", "Sinhagad Rd", 18.4685, 73.8205},
                {"HNG", "Hingne Khurd", "Sinhagad Rd", 18.4788, 73.8285},
                {"RJB", "Rajaram Bridge", "Sinhagad Rd", 18.4875, 73.8375},
                {"DND", "Dandekar Bridge", "Parvati", 18.4962, 73.8475}
        };

        for (Object[] row : data) {
            TransitStop stop = new TransitStop(
                    (String) row[0],
                    (String) row[1],
                    (String) row[2],
                    (Double) row[3],
                    (Double) row[4],
                    true,
                    true
            );
            stops.put(stop.getStopCode(), stopRepository.save(stop));
        }
    }

    private TransitRoute createRoute(
            String code,
            String name,
            String origin,
            String destination,
            String color,
            int headwayMin,
            double avgSpeedKmh,
            List<String> stopCodes,
            Map<String, TransitStop> stopMap
    ) {
        TransitRoute route = new TransitRoute();
        route.setRouteCode(code);
        route.setName(name);
        route.setOrigin(origin);
        route.setDestination(destination);
        route.setColorHex(color);
        route.setHeadwayMinutes(headwayMin);
        route.setAvgScheduledSpeedKmh(avgSpeedKmh);
        route.setActive(true);

        List<TransitStop> orderedStops = new ArrayList<>();
        for (String sc : stopCodes) {
            TransitStop s = stopMap.get(sc);
            if (s != null) {
                orderedStops.add(s);
            }
        }
        List<double[]> polyline = osrmRoutingService.getSeededOrOsrmShape(code, orderedStops);
        route.setPolylineJson(GeoUtils.toPolylineJson(polyline));
        TransitRoute saved = routeRepository.save(route);

        double totalRoadDist = Math.max(500.0, GeoUtils.totalPolylineLengthMeters(polyline));
        int seq = 1;
        for (TransitStop s : orderedStops) {
            double ratio = GeoUtils.projectRatioAlongPolyline(polyline, s.getLatitude(), s.getLongitude());
            double cumDist = ratio * totalRoadDist;
            RouteStop rs = new RouteStop();
            rs.setRoute(saved);
            rs.setStop(s);
            rs.setSequenceOrder(seq++);
            rs.setDistanceFromStartMeters(Math.round(cumDist));
            int schedMin = (int) Math.round((cumDist / 1000.0) / avgSpeedKmh * 60.0) + (seq - 2);
            rs.setScheduledMinutesFromStart(Math.max(0, schedMin));
            routeStopRepository.save(rs);
        }
        return saved;
    }

    private void seedFleet(List<TransitRoute> routes) {
        String[] depots = {"Swargate Depot", "Katraj Depot", "Kothrud Depot", "Nigdi Depot", "Hadapsar Depot", "Pune Station Depot"};
        int counter = 1;
        for (int rIdx = 0; rIdx < routes.size(); rIdx++) {
            TransitRoute route = routes.get(rIdx);
            int busesPerRoute = (rIdx < 5) ? 3 : 2;
            for (int b = 0; b < busesPerRoute; b++) {
                BusVehicle bus = new BusVehicle();
                bus.setFleetNumber(String.format("PMP-%s%d", route.getRouteCode(), b + 1));
                bus.setRegistrationNumber(String.format("MH-12-PQ-%04d", 4100 + counter));
                bus.setDepot(depots[(rIdx + b) % depots.length]);
                bus.setCapacity(b % 2 == 0 ? 54 : 46);
                bus.setAcBus((counter % 2) == 0);
                bus.setElectric((counter % 3) == 0);
                bus.setStatus(VehicleStatus.IN_SERVICE);
                bus.setAssignedRoute(route);
                busVehicleRepository.save(bus);
                counter++;
            }
        }
    }

    private void seedHistoricalTravelPatterns(List<TransitRoute> routes) {
        Random rnd = new Random(101);
        List<SegmentTravelRecord> batch = new ArrayList<>();
        Instant baseTime = Instant.now().minus(3, ChronoUnit.DAYS);

        for (TransitRoute route : routes) {
            List<RouteStop> rStops = routeStopRepository.findByRouteIdOrderBySequenceOrderAsc(route.getId());
            for (int i = 0; i < rStops.size() - 1; i++) {
                RouteStop a = rStops.get(i);
                RouteStop b = rStops.get(i + 1);
                double segDist = Math.max(250.0, b.getDistanceFromStartMeters() - a.getDistanceFromStartMeters());
                double scheduledSec = Math.max(60.0,
                        (b.getScheduledMinutesFromStart() - a.getScheduledMinutesFromStart()) * 60.0);

                // Populate realistic hourly travel curves across all 24 hours
                for (int hour = 0; hour < 24; hour++) {
                    double congestionMultiplier = peakCongestionMultiplier(hour);
                    for (int sample = 0; sample < 2; sample++) {
                        double jitter = 0.92 + rnd.nextDouble() * 0.16;
                        double actualSec = scheduledSec * congestionMultiplier * jitter;
                        double speedKmh = Math.max(7.5, Math.min(42.0, (segDist / actualSec) * 3.6));

                        SegmentTravelRecord rec = new SegmentTravelRecord();
                        rec.setRouteId(route.getId());
                        rec.setFromStopId(a.getStop().getId());
                        rec.setToStopId(b.getStop().getId());
                        rec.setHourOfDay(hour);
                        rec.setWeekend(sample == 1 && hour % 2 == 0);
                        rec.setActualTravelSeconds(Math.round(actualSec));
                        rec.setScheduledTravelSeconds(Math.round(scheduledSec));
                        rec.setAverageSpeedKmh(Math.round(speedKmh * 10.0) / 10.0);
                        rec.setRecordedAt(baseTime.plus(hour, ChronoUnit.HOURS));
                        batch.add(rec);

                        SegmentTravelRecord rev = new SegmentTravelRecord();
                        rev.setRouteId(route.getId());
                        rev.setFromStopId(b.getStop().getId());
                        rev.setToStopId(a.getStop().getId());
                        rev.setHourOfDay(hour);
                        rev.setWeekend(sample == 1 && hour % 2 == 0);
                        rev.setActualTravelSeconds(Math.round(actualSec * (0.97 + rnd.nextDouble() * 0.06)));
                        rev.setScheduledTravelSeconds(Math.round(scheduledSec));
                        rev.setAverageSpeedKmh(Math.round(speedKmh * 10.0) / 10.0);
                        rev.setRecordedAt(baseTime.plus(hour, ChronoUnit.HOURS));
                        batch.add(rev);
                    }
                }
            }
        }
        segmentRecordRepository.saveAll(batch);
    }

    private double peakCongestionMultiplier(int hour) {
        if (hour >= 9 && hour <= 11) {
            return 1.38; // Morning Pune IT/office peak
        }
        if (hour >= 17 && hour <= 20) {
            return 1.52; // Evening peak around Swargate / Deccan / Hinjawadi
        }
        if (hour >= 12 && hour <= 16) {
            return 1.12;
        }
        if (hour >= 6 && hour <= 8) {
            return 1.05;
        }
        return 0.88; // Late night / early morning free flow
    }

    private void seedInitialDisruptionsAndAlerts(List<TransitRoute> routes, Map<String, TransitStop> stops) {
        if (!routes.isEmpty()) {
            DisruptionEvent d1 = new DisruptionEvent();
            d1.setRouteId(routes.get(0).getId());
            d1.setStopId(stops.get("SWG").getId());
            d1.setType(DisruptionType.TRAFFIC_CONGESTION);
            d1.setSeverity(DisruptionSeverity.MEDIUM);
            d1.setTitle("Peak congestion near Swargate Metro Flyover");
            d1.setDescription("Heavy intersection queue adding ~4 min along Satara Road corridor.");
            d1.setDelayPenaltySeconds(240);
            d1.setReportedBy("PMPML Control Room");
            d1.setActive(true);
            disruptionRepository.save(d1);

            DisruptionEvent d2 = new DisruptionEvent();
            d2.setRouteId(routes.get(4).getId());
            d2.setStopId(stops.get("WKD").getId());
            d2.setType(DisruptionType.SIGNAL_FAILURE);
            d2.setSeverity(DisruptionSeverity.HIGH);
            d2.setTitle("Signal synchronization delay at Wakad Bridge");
            d2.setDescription("IT Park shuttle corridor experiencing slower throughput towards Hinjawadi.");
            d2.setDelayPenaltySeconds(330);
            d2.setReportedBy("Traffic Integration");
            d2.setActive(true);
            disruptionRepository.save(d2);

            PassengerAlertSubscription sub = new PassengerAlertSubscription();
            sub.setPassengerName("Aarav (Daily Commuter)");
            sub.setChannel("WEB_PUSH");
            sub.setRouteId(routes.get(0).getId());
            sub.setStopId(stops.get("SWG").getId());
            sub.setNotifyMinutesBefore(6);
            sub.setNotifyOnDelay(true);
            sub.setNotifyOnOvercrowding(true);
            subscriptionRepository.save(sub);
        }
    }
}
