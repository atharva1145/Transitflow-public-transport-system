package com.transitflow.dto;

public record GtfsImportResult(
        int stopsImported,
        int routesImported,
        int routeStopsLinked,
        int shapesLoaded,
        String sourceName
) {
}
