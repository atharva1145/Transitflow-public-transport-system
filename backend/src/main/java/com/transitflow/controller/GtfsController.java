package com.transitflow.controller;

import com.transitflow.dto.GtfsImportResult;
import com.transitflow.service.GtfsImportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/gtfs")
public class GtfsController {

    private final GtfsImportService gtfsImportService;

    public GtfsController(GtfsImportService gtfsImportService) {
        this.gtfsImportService = gtfsImportService;
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public GtfsImportResult importGtfsZip(@RequestParam("file") MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded GTFS zip file is empty");
        }
        return gtfsImportService.importGtfsZip(file);
    }

    @GetMapping("/export-sample")
    public ResponseEntity<byte[]> exportCurrentGtfsZip() throws IOException {
        byte[] bytes = gtfsImportService.exportCurrentNetworkAsGtfsZip();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"pmpml-transitflow-gtfs.zip\"")
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(bytes);
    }
}
