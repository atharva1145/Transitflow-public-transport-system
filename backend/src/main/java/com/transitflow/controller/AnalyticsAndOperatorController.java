package com.transitflow.controller;

import com.transitflow.dto.RouteAnalyticsDto;
import com.transitflow.dto.SystemOverviewDto;
import com.transitflow.service.AnalyticsService;
import com.transitflow.service.VehicleSimulatorService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class AnalyticsAndOperatorController {

    private final AnalyticsService analyticsService;
    private final VehicleSimulatorService simulatorService;

    public AnalyticsAndOperatorController(
            AnalyticsService analyticsService,
            VehicleSimulatorService simulatorService
    ) {
        this.analyticsService = analyticsService;
        this.simulatorService = simulatorService;
    }

    @GetMapping("/analytics/overview")
    public SystemOverviewDto getOverview() {
        return analyticsService.getSystemOverview();
    }

    @GetMapping("/analytics/routes/{routeId}")
    public RouteAnalyticsDto getRouteAnalytics(@PathVariable Long routeId) {
        return analyticsService.getRouteAnalytics(routeId);
    }

    @PostMapping("/operator/simulator")
    public Map<String, Object> configureSimulator(
            @RequestParam(required = false) Boolean running,
            @RequestParam(required = false) Double speedMultiplier
    ) {
        if (running != null) {
            simulatorService.setRunning(running);
        }
        if (speedMultiplier != null) {
            simulatorService.setSpeedMultiplier(speedMultiplier);
        }
        return Map.of(
                "running", simulatorService.isRunning(),
                "speedMultiplier", simulatorService.getSpeedMultiplier()
        );
    }

    @PostMapping("/operator/trigger-tick")
    public Map<String, Object> triggerSimulatorTick() {
        simulatorService.tick();
        return Map.of("status", "ticked");
    }
}
