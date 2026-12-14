package com.transitflow.service;

import com.transitflow.domain.RouteStop;
import com.transitflow.domain.TransitRoute;
import com.transitflow.domain.TransitStop;
import com.transitflow.dto.GtfsImportResult;
import com.transitflow.repository.RouteStopRepository;
import com.transitflow.repository.TransitRouteRepository;
import com.transitflow.repository.TransitStopRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

@Service
public class GtfsImportService {

    private final TransitStopRepository stopRepository;
    private final TransitRouteRepository routeRepository;
    private final RouteStopRepository routeStopRepository;

    public GtfsImportService(
            TransitStopRepository stopRepository,
            TransitRouteRepository routeRepository,
            RouteStopRepository routeStopRepository
    ) {
        this.stopRepository = stopRepository;
        this.routeRepository = routeRepository;
        this.routeStopRepository = routeStopRepository;
    }

    @Transactional
    public GtfsImportResult importGtfsZip(MultipartFile file) throws IOException {
        Map<String, byte[]> files = new HashMap<>();
        try (ZipInputStream zis = new ZipInputStream(file.getInputStream())) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    String name = new File(entry.getName()).getName().toLowerCase(Locale.ROOT);
                    files.put(name, zis.readAllBytes());
                }
            }
        }

        int stopsImported = 0;
        Map<String, TransitStop> stopsByCode = new HashMap<>();
        if (files.containsKey("stops.txt")) {
            for (CSVRecord r : parseCsv(files.get("stops.txt"))) {
                String stopCode = value(r, "stop_id");
                String name = value(r, "stop_name");
                if (stopCode.isBlank() || name.isBlank()) {
                    continue;
                }
                double lat = Double.parseDouble(value(r, "stop_lat"));
                double lon = Double.parseDouble(value(r, "stop_lon"));
                TransitStop stop = stopRepository.findByStopCode(stopCode).orElseGet(TransitStop::new);
                stop.setStopCode(stopCode);
                stop.setName(name);
                stop.setArea(valueOrDefault(r, "zone_id", "Pune"));
                stop.setLatitude(lat);
                stop.setLongitude(lon);
                stop = stopRepository.save(stop);
                stopsByCode.put(stopCode, stop);
                stopsImported++;
            }
        }

        Map<String, List<double[]>> shapesById = new HashMap<>();
        if (files.containsKey("shapes.txt")) {
            Map<String, List<ShapePt>> rawShapes = new HashMap<>();
            for (CSVRecord r : parseCsv(files.get("shapes.txt"))) {
                String shapeId = value(r, "shape_id");
                if (shapeId.isBlank()) continue;
                double lat = Double.parseDouble(value(r, "shape_pt_lat"));
                double lon = Double.parseDouble(value(r, "shape_pt_lon"));
                int seq = Integer.parseInt(valueOrDefault(r, "shape_pt_sequence", "0"));
                rawShapes.computeIfAbsent(shapeId, k -> new ArrayList<>()).add(new ShapePt(seq, lat, lon));
            }
            for (Map.Entry<String, List<ShapePt>> e : rawShapes.entrySet()) {
                e.getValue().sort(Comparator.comparingInt(ShapePt::seq));
                shapesById.put(e.getKey(), e.getValue().stream().map(p -> new double[]{p.lat(), p.lon()}).toList());
            }
        }

        int routesImported = 0;
        Map<String, TransitRoute> routesByGtfsId = new HashMap<>();
        if (files.containsKey("routes.txt")) {
            for (CSVRecord r : parseCsv(files.get("routes.txt"))) {
                String gtfsRouteId = value(r, "route_id");
                String shortName = valueOrDefault(r, "route_short_name", gtfsRouteId);
                String longName = valueOrDefault(r, "route_long_name", "Route " + shortName);
                String color = valueOrDefault(r, "route_color", "0ea5e9");
                if (!color.startsWith("#")) color = "#" + color;

                TransitRoute route = routeRepository.findByRouteCode(shortName).orElseGet(TransitRoute::new);
                route.setRouteCode(shortName);
                route.setName(longName);
                route.setColorHex(color);
                route.setActive(true);
                route = routeRepository.save(route);
                routesByGtfsId.put(gtfsRouteId, route);
                routesImported++;
            }
        }

        // Map one representative trip per route from trips.txt + stop_times.txt
        Map<String, String> tripToRoute = new HashMap<>();
        Map<String, String> tripToShape = new HashMap<>();
        Map<String, String> routeRepresentativeTrip = new HashMap<>();
        if (files.containsKey("trips.txt")) {
            for (CSVRecord r : parseCsv(files.get("trips.txt"))) {
                String routeId = value(r, "route_id");
                String tripId = value(r, "trip_id");
                String shapeId = valueOrDefault(r, "shape_id", "");
                if (routeId.isBlank() || tripId.isBlank()) continue;
                tripToRoute.put(tripId, routeId);
                if (!shapeId.isBlank()) tripToShape.put(tripId, shapeId);
                routeRepresentativeTrip.putIfAbsent(routeId, tripId);
            }
        }

        int linksCreated = 0;
        if (files.containsKey("stop_times.txt")) {
            Map<String, List<StopTimeRow>> stopTimesByTrip = new HashMap<>();
            for (CSVRecord r : parseCsv(files.get("stop_times.txt"))) {
                String tripId = value(r, "trip_id");
                if (!routeRepresentativeTrip.containsValue(tripId)) continue;
                String stopId = value(r, "stop_id");
                int seq = Integer.parseInt(valueOrDefault(r, "stop_sequence", "1"));
                String arr = valueOrDefault(r, "arrival_time", "08:00:00");
                stopTimesByTrip.computeIfAbsent(tripId, k -> new ArrayList<>())
                        .add(new StopTimeRow(stopId, seq, parseGtfsMinutes(arr)));
            }

            for (Map.Entry<String, String> e : routeRepresentativeTrip.entrySet()) {
                TransitRoute route = routesByGtfsId.get(e.getKey());
                if (route == null) continue;
                List<StopTimeRow> rows = stopTimesByTrip.getOrDefault(e.getValue(), List.of());
                if (rows.isEmpty()) continue;

                rows.sort(Comparator.comparingInt(StopTimeRow::seq));
                routeStopRepository.deleteByRouteId(route.getId());
                routeStopRepository.flush();

                int startMin = rows.get(0).minutes();
                double cumDist = 0.0;
                TransitStop prev = null;
                List<double[]> fallbackShape = new ArrayList<>();

                int order = 1;
                for (StopTimeRow row : rows) {
                    TransitStop stop = stopsByCode.getOrDefault(row.stopId(),
                            stopRepository.findByStopCode(row.stopId()).orElse(null));
                    if (stop == null) continue;
                    if (prev != null) {
                        cumDist += GeoUtils.haversineMeters(prev.getLatitude(), prev.getLongitude(),
                                stop.getLatitude(), stop.getLongitude());
                    }
                    RouteStop rs = new RouteStop();
                    rs.setRoute(route);
                    rs.setStop(stop);
                    rs.setSequenceOrder(order++);
                    rs.setDistanceFromStartMeters(cumDist);
                    rs.setScheduledMinutesFromStart(Math.max(0, row.minutes() - startMin));
                    routeStopRepository.save(rs);
                    fallbackShape.add(new double[]{stop.getLatitude(), stop.getLongitude()});
                    prev = stop;
                    linksCreated++;
                }

                String shapeId = tripToShape.get(e.getValue());
                List<double[]> shapePts = shapeId != null ? shapesById.getOrDefault(shapeId, fallbackShape) : fallbackShape;
                route.setPolylineJson(GeoUtils.toPolylineJson(shapePts));
                if (!rows.isEmpty() && prev != null) {
                    TransitStop first = stopsByCode.get(rows.get(0).stopId());
                    if (first != null) route.setOrigin(first.getName());
                    route.setDestination(prev.getName());
                }
                routeRepository.save(route);
            }
        }

        return new GtfsImportResult(
                stopsImported,
                routesImported,
                linksCreated,
                shapesById.size(),
                file.getOriginalFilename() != null ? file.getOriginalFilename() : "gtfs.zip"
        );
    }

    public byte[] exportCurrentNetworkAsGtfsZip() throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(baos)) {
            writeCsvEntry(zos, "agency.txt", new String[]{"agency_id", "agency_name", "agency_url", "agency_timezone"},
                    Collections.singletonList(new String[]{"PMPML", "Pune Mahanagar Parivahan Mahamandal Ltd", "https://pmpml.org", "Asia/Kolkata"}));

            List<TransitStop> stops = stopRepository.findAll();
            List<String[]> stopRows = stops.stream().map(s -> new String[]{
                    s.getStopCode(), s.getName(), String.valueOf(s.getLatitude()),
                    String.valueOf(s.getLongitude()), s.getArea() != null ? s.getArea() : "Pune"
            }).toList();
            writeCsvEntry(zos, "stops.txt", new String[]{"stop_id", "stop_name", "stop_lat", "stop_lon", "zone_id"}, stopRows);

            List<TransitRoute> routes = routeRepository.findAll();
            List<String[]> routeRows = routes.stream().map(r -> new String[]{
                    "R-" + r.getRouteCode(), "PMPML", r.getRouteCode(), r.getName(), "3",
                    r.getColorHex().replace("#", "")
            }).toList();
            writeCsvEntry(zos, "routes.txt",
                    new String[]{"route_id", "agency_id", "route_short_name", "route_long_name", "route_type", "route_color"},
                    routeRows);

            List<String[]> tripRows = new ArrayList<>();
            List<String[]> stopTimeRows = new ArrayList<>();
            List<String[]> shapeRows = new ArrayList<>();

            for (TransitRoute r : routes) {
                String gtfsRouteId = "R-" + r.getRouteCode();
                String tripId = "T-" + r.getRouteCode() + "-01";
                String shapeId = "SH-" + r.getRouteCode();
                tripRows.add(new String[]{gtfsRouteId, "WEEKDAY", tripId, r.getDestination(), shapeId});

                List<RouteStop> rStops = routeStopRepository.findByRouteIdOrderBySequenceOrderAsc(r.getId());
                for (RouteStop rs : rStops) {
                    int totalMin = 8 * 60 + rs.getScheduledMinutesFromStart();
                    String time = String.format("%02d:%02d:00", totalMin / 60, totalMin % 60);
                    stopTimeRows.add(new String[]{
                            tripId, time, time, rs.getStop().getStopCode(), String.valueOf(rs.getSequenceOrder())
                    });
                }

                List<double[]> pts = GeoUtils.parsePolyline(r.getPolylineJson());
                for (int i = 0; i < pts.size(); i++) {
                    shapeRows.add(new String[]{
                            shapeId, String.valueOf(pts.get(i)[0]), String.valueOf(pts.get(i)[1]), String.valueOf(i + 1)
                    });
                }
            }

            writeCsvEntry(zos, "trips.txt", new String[]{"route_id", "service_id", "trip_id", "trip_headsign", "shape_id"}, tripRows);
            writeCsvEntry(zos, "stop_times.txt", new String[]{"trip_id", "arrival_time", "departure_time", "stop_id", "stop_sequence"}, stopTimeRows);
            writeCsvEntry(zos, "shapes.txt", new String[]{"shape_id", "shape_pt_lat", "shape_pt_lon", "shape_pt_sequence"}, shapeRows);
        }
        return baos.toByteArray();
    }

    private void writeCsvEntry(ZipOutputStream zos, String filename, String[] header, List<String[]> rows) throws IOException {
        zos.putNextEntry(new ZipEntry(filename));
        StringWriter sw = new StringWriter();
        try (CSVPrinter printer = new CSVPrinter(sw, CSVFormat.DEFAULT.builder().setHeader(header).build())) {
            for (String[] row : rows) {
                printer.printRecord((Object[]) row);
            }
        }
        zos.write(sw.toString().getBytes(StandardCharsets.UTF_8));
        zos.closeEntry();
    }

    private List<CSVRecord> parseCsv(byte[] bytes) throws IOException {
        Reader reader = new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8);
        CSVParser parser = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setTrim(true)
                .build()
                .parse(reader);
        return parser.getRecords();
    }

    private String value(CSVRecord r, String col) {
        return r.isMapped(col) ? Optional.ofNullable(r.get(col)).orElse("").trim() : "";
    }

    private String valueOrDefault(CSVRecord r, String col, String fallback) {
        String v = value(r, col);
        return v.isBlank() ? fallback : v;
    }

    private int parseGtfsMinutes(String hhmmss) {
        try {
            String[] parts = hhmmss.split(":");
            return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
        } catch (Exception ex) {
            return 480;
        }
    }

    private record ShapePt(int seq, double lat, double lon) {
    }

    private record StopTimeRow(String stopId, int seq, int minutes) {
    }
}
