package com.transitflow;

import com.transitflow.domain.DisruptionSeverity;
import com.transitflow.domain.DisruptionType;
import com.transitflow.dto.*;
import com.transitflow.service.GtfsImportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TransitFlowIntegrationTests {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private GtfsImportService gtfsImportService;

    private String loginAsOperator() {
        ResponseEntity<Map<String, Object>> loginResp = restTemplate.exchange(
                "/api/auth/login",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("username", "operator", "password", "transitflow-op-2026")),
                new ParameterizedTypeReference<>() {}
        );
        assertThat(loginResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(loginResp.getBody()).isNotNull();
        return (String) loginResp.getBody().get("token");
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    @Test
    void seededPuneNetworkHasRoadSnappedPolylinesAndLiveVehicles() {
        ResponseEntity<RouteDto[]> routesResp = restTemplate.getForEntity("/api/routes", RouteDto[].class);
        assertThat(routesResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(routesResp.getBody()).isNotNull().hasSizeGreaterThanOrEqualTo(8);
        RouteDto route103 = routesResp.getBody()[0];
        assertThat(route103.polyline().size()).isGreaterThan(route103.stops().size());

        ResponseEntity<LiveVehicleState[]> liveResp = restTemplate.getForEntity("/api/telemetry/live", LiveVehicleState[].class);
        assertThat(liveResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(liveResp.getBody()).isNotNull().hasSizeGreaterThanOrEqualTo(15);
    }

    @Test
    void nearbyStopsPatternEtaWindowAndTripPlannerWork() {
        ResponseEntity<StopDto[]> swargateNearby = restTemplate.getForEntity(
                "/api/stops/nearby?lat=18.4990&lon=73.8583&radiusMeters=1500", StopDto[].class);
        assertThat(swargateNearby.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(swargateNearby.getBody()).isNotNull().isNotEmpty();
        Long swargateId = swargateNearby.getBody()[0].id();

        ResponseEntity<StopDto[]> hinjawadiNearby = restTemplate.getForEntity(
                "/api/stops/nearby?lat=18.5936&lon=73.7380&radiusMeters=1500", StopDto[].class);
        assertThat(hinjawadiNearby.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(hinjawadiNearby.getBody()).isNotNull().isNotEmpty();
        Long hinjawadiId = hinjawadiNearby.getBody()[0].id();

        ResponseEntity<StopEtaPrediction[]> arrivals = restTemplate.getForEntity(
                "/api/stops/" + swargateId + "/arrivals", StopEtaPrediction[].class);
        assertThat(arrivals.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(arrivals.getBody()).isNotNull();
        if (arrivals.getBody().length > 0) {
            StopEtaPrediction first = arrivals.getBody()[0];
            assertThat(first.predictedArrivalSeconds()).isGreaterThan(0);
            assertThat(first.minArrivalSeconds()).isLessThanOrEqualTo(first.predictedArrivalSeconds());
            assertThat(first.maxArrivalSeconds()).isGreaterThanOrEqualTo(first.predictedArrivalSeconds());
            assertThat(first.predictionBasis()).contains("Historical Pattern");
        }

        ResponseEntity<TripPlanOption[]> plans = restTemplate.getForEntity(
                "/api/routes/plan?fromStopId=" + swargateId + "&toStopId=" + hinjawadiId,
                TripPlanOption[].class);
        assertThat(plans.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(plans.getBody()).isNotNull().isNotEmpty();
        assertThat(plans.getBody()[0].totalEstimatedMinutes()).isGreaterThan(0);
    }

    @Test
    void operatorSecurityEnforcesAuthWhileJwtAllowsIngestionAndDisruptions() {
        DisruptionCreateRequest unauthDisruption = new DisruptionCreateRequest(
                1L, null, null, DisruptionType.DETOUR, DisruptionSeverity.LOW,
                "Unauthorized test", "Should be rejected", 60, "Anon"
        );
        ResponseEntity<String> unauthResp = restTemplate.postForEntity("/api/disruptions", unauthDisruption, String.class);
        assertThat(unauthResp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        String token = loginAsOperator();
        HttpHeaders headers = authHeaders(token);

        GpsIngestRequest ping = new GpsIngestRequest(
                null, "PMP-1031", null, 18.4992, 73.8581, 24.5, 10.0, 78, null, null);
        ResponseEntity<LiveVehicleState> ingested = restTemplate.exchange(
                "/api/telemetry/gps", HttpMethod.POST, new HttpEntity<>(ping, headers), LiveVehicleState.class);
        assertThat(ingested.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ingested.getBody()).isNotNull();
        assertThat(ingested.getBody().occupancyPercent()).isEqualTo(78);

        DisruptionCreateRequest disruptionReq = new DisruptionCreateRequest(
                ingested.getBody().routeId(), null, null,
                DisruptionType.DETOUR, DisruptionSeverity.MEDIUM,
                "Test diversion at Tilak Road", "Road work diversion", 180, "JUnit"
        );
        ResponseEntity<String> created = restTemplate.exchange(
                "/api/disruptions", HttpMethod.POST, new HttpEntity<>(disruptionReq, headers), String.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void gtfsRtProtobufExportAndIngestRoundTripWorks() {
        ResponseEntity<byte[]> pbResp = restTemplate.getForEntity("/api/gtfs-rt/vehicle-positions.pb", byte[].class);
        assertThat(pbResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(pbResp.getBody()).isNotNull();
        assertThat(pbResp.getBody().length).isGreaterThan(50);

        String token = loginAsOperator();
        HttpHeaders headers = authHeaders(token);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);

        ResponseEntity<Map<String, Object>> ingestResp = restTemplate.exchange(
                "/api/gtfs-rt/ingest-pb", HttpMethod.POST, new HttpEntity<>(pbResp.getBody(), headers),
                new ParameterizedTypeReference<>() {});
        assertThat(ingestResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(((Number) ingestResp.getBody().get("ingestedVehicles")).intValue()).isGreaterThanOrEqualTo(15);
    }

    @Test
    void gtfsExportAndReimportRoundTripWorks() throws Exception {
        byte[] gtfsZip = gtfsImportService.exportCurrentNetworkAsGtfsZip();
        assertThat(gtfsZip.length).isGreaterThan(500);

        MockMultipartFile file = new MockMultipartFile(
                "file", "pmpml-gtfs.zip", "application/zip", gtfsZip);
        GtfsImportResult result = gtfsImportService.importGtfsZip(file);
        assertThat(result.stopsImported()).isGreaterThanOrEqualTo(40);
        assertThat(result.routesImported()).isGreaterThanOrEqualTo(8);
    }

    @Test
    void analyticsOverviewReturnsHourlyPatterns() {
        ResponseEntity<SystemOverviewDto> overview = restTemplate.getForEntity(
                "/api/analytics/overview", SystemOverviewDto.class);
        assertThat(overview.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(overview.getBody()).isNotNull();
        assertThat(overview.getBody().networkHourlyPattern()).hasSize(24);
        assertThat(overview.getBody().historicalSamplesCount()).isGreaterThan(100);
    }
}
