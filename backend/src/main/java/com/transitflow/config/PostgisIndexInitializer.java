package com.transitflow.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "transitflow.storage.spatial-mode", havingValue = "postgis")
public class PostgisIndexInitializer {

    private final JdbcTemplate jdbcTemplate;

    public PostgisIndexInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void ensureSpatialLocationColumnAndGistIndex() {
        try {
            jdbcTemplate.execute("CREATE EXTENSION IF NOT EXISTS postgis");
            jdbcTemplate.execute("ALTER TABLE transit_stops ADD COLUMN IF NOT EXISTS location geography(Point, 4326)");
            jdbcTemplate.execute(
                    "UPDATE transit_stops SET location = ST_SetSRID(ST_MakePoint(longitude, latitude), 4326)::geography WHERE location IS NULL");
            jdbcTemplate.execute(
                    "CREATE INDEX IF NOT EXISTS idx_transit_stops_location_gist ON transit_stops USING GIST (location)");
            jdbcTemplate.execute(
                    "CREATE OR REPLACE FUNCTION sync_transit_stop_location() RETURNS trigger AS $$ " +
                            "BEGIN " +
                            "NEW.location := ST_SetSRID(ST_MakePoint(NEW.longitude, NEW.latitude), 4326)::geography; " +
                            "RETURN NEW; " +
                            "END; $$ LANGUAGE plpgsql");
            jdbcTemplate.execute(
                    "DROP TRIGGER IF EXISTS trg_sync_transit_stop_location ON transit_stops");
            jdbcTemplate.execute(
                    "CREATE TRIGGER trg_sync_transit_stop_location BEFORE INSERT OR UPDATE ON transit_stops " +
                            "FOR EACH ROW EXECUTE FUNCTION sync_transit_stop_location()");
        } catch (Exception ignored) {
            // SpatialStopService falls back cleanly if PostGIS DDL cannot run
        }
    }
}
