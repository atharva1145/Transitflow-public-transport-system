package com.transitflow.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Collections;
import java.util.List;

public final class GeoUtils {

    private static final double EARTH_RADIUS_METERS = 6_371_000.0;
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private GeoUtils() {
    }

    public static double haversineMeters(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_METERS * c;
    }

    public static double bearingDegrees(double lat1, double lon1, double lat2, double lon2) {
        double phi1 = Math.toRadians(lat1);
        double phi2 = Math.toRadians(lat2);
        double dLambda = Math.toRadians(lon2 - lon1);
        double y = Math.sin(dLambda) * Math.cos(phi2);
        double x = Math.cos(phi1) * Math.sin(phi2)
                - Math.sin(phi1) * Math.cos(phi2) * Math.cos(dLambda);
        double theta = Math.atan2(y, x);
        return (Math.toDegrees(theta) + 360.0) % 360.0;
    }

    public static List<double[]> parsePolyline(String polylineJson) {
        if (polylineJson == null || polylineJson.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return MAPPER.readValue(polylineJson, new TypeReference<>() {
            });
        } catch (Exception ex) {
            return Collections.emptyList();
        }
    }

    public static String toPolylineJson(List<double[]> points) {
        try {
            return MAPPER.writeValueAsString(points);
        } catch (Exception ex) {
            return "[]";
        }
    }

    public static double totalPolylineLengthMeters(List<double[]> points) {
        if (points == null || points.size() < 2) {
            return 0.0;
        }
        double total = 0.0;
        for (int i = 1; i < points.size(); i++) {
            total += haversineMeters(points.get(i - 1)[0], points.get(i - 1)[1],
                    points.get(i)[0], points.get(i)[1]);
        }
        return total;
    }

    public static InterpolatedPoint pointAtRatio(List<double[]> points, double ratio) {
        if (points == null || points.isEmpty()) {
            return new InterpolatedPoint(18.5204, 73.8567, 0.0);
        }
        if (points.size() == 1) {
            return new InterpolatedPoint(points.get(0)[0], points.get(0)[1], 0.0);
        }
        double clamped = Math.max(0.0, Math.min(1.0, ratio));
        double total = totalPolylineLengthMeters(points);
        if (total <= 0.0) {
            return new InterpolatedPoint(points.get(0)[0], points.get(0)[1], 0.0);
        }
        double targetDist = total * clamped;
        double covered = 0.0;
        for (int i = 1; i < points.size(); i++) {
            double[] a = points.get(i - 1);
            double[] b = points.get(i);
            double segLen = haversineMeters(a[0], a[1], b[0], b[1]);
            if (covered + segLen >= targetDist || i == points.size() - 1) {
                double localRatio = segLen > 0 ? Math.max(0.0, Math.min(1.0, (targetDist - covered) / segLen)) : 0.0;
                double lat = a[0] + (b[0] - a[0]) * localRatio;
                double lon = a[1] + (b[1] - a[1]) * localRatio;
                double heading = bearingDegrees(a[0], a[1], b[0], b[1]);
                return new InterpolatedPoint(lat, lon, heading);
            }
            covered += segLen;
        }
        double[] last = points.get(points.size() - 1);
        return new InterpolatedPoint(last[0], last[1], 0.0);
    }

    public static double projectRatioAlongPolyline(List<double[]> points, double lat, double lon) {
        if (points == null || points.size() < 2) {
            return 0.0;
        }
        double total = totalPolylineLengthMeters(points);
        if (total <= 0.0) {
            return 0.0;
        }
        double bestDist = Double.MAX_VALUE;
        double bestAlong = 0.0;
        double covered = 0.0;
        for (int i = 1; i < points.size(); i++) {
            double[] a = points.get(i - 1);
            double[] b = points.get(i);
            double segLen = haversineMeters(a[0], a[1], b[0], b[1]);
            double dLat = b[0] - a[0];
            double dLon = b[1] - a[1];
            double denom = dLat * dLat + dLon * dLon;
            double t = denom > 0 ? ((lat - a[0]) * dLat + (lon - a[1]) * dLon) / denom : 0.0;
            t = Math.max(0.0, Math.min(1.0, t));
            double projLat = a[0] + t * dLat;
            double projLon = a[1] + t * dLon;
            double dist = haversineMeters(lat, lon, projLat, projLon);
            if (dist < bestDist) {
                bestDist = dist;
                bestAlong = covered + t * segLen;
            }
            covered += segLen;
        }
        return Math.max(0.0, Math.min(1.0, bestAlong / total));
    }

    public record InterpolatedPoint(double latitude, double longitude, double heading) {
    }
}
