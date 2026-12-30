package com.turfballers.controller;

import com.turfballers.dto.Responses.*;
import com.turfballers.exception.ApiException;
import com.turfballers.service.ReportExporter;
import com.turfballers.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api")
public class ReportController {
    private final ReportService reports;
    private final ReportExporter exporter;

    ReportController(ReportService reports, ReportExporter exporter) {
        this.reports = reports;
        this.exporter = exporter;
    }

    @GetMapping("/dashboard/stats")
    Dashboard dashboard() {
        return reports.dashboard();
    }

    @GetMapping("/reports/{period}")
    ResponseEntity<?> report(@PathVariable String period,
                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                             @RequestParam(defaultValue = "json") String format) {
        Report report = reports.report(period, date);
        return switch (format) {
            case "json" -> ResponseEntity.ok(report);
            case "pdf" -> file(exporter.pdf(report), report, "pdf", MediaType.APPLICATION_PDF);
            case "xlsx" -> file(exporter.excel(report), report, "xlsx",
                    MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
            default -> throw ApiException.badRequest("format must be json, pdf or xlsx");
        };
    }

    private ResponseEntity<byte[]> file(byte[] bytes, Report r, String extension, MediaType type) {
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"turfballers-" + r.period() + "-" + r.from() + "." + extension + "\"")
                .body(bytes);
    }
}
