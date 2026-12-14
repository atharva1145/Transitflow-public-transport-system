package com.transitflow.controller;

import com.transitflow.domain.DisruptionEvent;
import com.transitflow.dto.DisruptionCreateRequest;
import com.transitflow.service.DisruptionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/disruptions")
public class DisruptionController {

    private final DisruptionService disruptionService;

    public DisruptionController(DisruptionService disruptionService) {
        this.disruptionService = disruptionService;
    }

    @GetMapping
    public List<DisruptionEvent> listDisruptions(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return activeOnly
                ? disruptionService.getActiveDisruptions()
                : disruptionService.getAllDisruptions();
    }

    @PostMapping
    public DisruptionEvent reportDisruption(@Valid @RequestBody DisruptionCreateRequest request) {
        return disruptionService.reportDisruption(request, false);
    }

    @PostMapping("/{id}/resolve")
    public DisruptionEvent resolveDisruption(@PathVariable Long id) {
        return disruptionService.resolveDisruption(id);
    }
}
