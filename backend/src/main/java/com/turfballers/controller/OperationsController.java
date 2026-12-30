package com.turfballers.controller;

import com.turfballers.dto.Requests;
import com.turfballers.dto.Responses.*;
import com.turfballers.entity.ActivityLog;
import com.turfballers.entity.Enums.ExpenseCategory;
import com.turfballers.repository.ActivityLogRepository;
import com.turfballers.service.OperationsService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
public class OperationsController {
    private final OperationsService operations;
    private final ActivityLogRepository logs;

    OperationsController(OperationsService operations, ActivityLogRepository logs) {
        this.operations = operations;
        this.logs = logs;
    }

    @GetMapping("/attendance")
    List<AttendanceView> attendance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return operations.attendance(from, to);
    }

    @PostMapping("/attendance")
    @ResponseStatus(HttpStatus.CREATED)
    AttendanceView mark(@Valid @RequestBody Requests.AttendanceForm body) {
        return operations.mark(body);
    }

    @PutMapping("/attendance/{id}")
    AttendanceView correct(@PathVariable Long id, @Valid @RequestBody Requests.AttendanceForm body) {
        return operations.correct(id, body);
    }

    @GetMapping("/expenses")
    PageResult<ExpenseView> expenses(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) ExpenseCategory category,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "false") boolean includeVoided,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return operations.expenses(search, category, from, to, includeVoided, page, size);
    }

    @PostMapping("/expenses")
    @ResponseStatus(HttpStatus.CREATED)
    ExpenseView addExpense(@Valid @RequestBody Requests.ExpenseForm body) {
        return operations.addExpense(body);
    }

    @PutMapping("/expenses/{id}")
    ExpenseView updateExpense(@PathVariable Long id, @Valid @RequestBody Requests.ExpenseForm body) {
        return operations.updateExpense(id, body);
    }

    @DeleteMapping("/expenses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void voidExpense(@PathVariable Long id, @Valid @RequestBody(required = false) Requests.VoidExpense body) {
        operations.voidExpense(id, body == null ? null : body.reason());
    }

    @GetMapping("/settings")
    SettingsView settings() {
        return operations.settings();
    }

    @PutMapping("/settings")
    SettingsView updateSettings(@Valid @RequestBody Requests.SettingsForm body) {
        return operations.updateSettings(body);
    }

    public record LogView(String actor, String action, String entityType, Long entityId, String details, String at) {
        static LogView of(ActivityLog l) {
            return new LogView(l.actor, l.action, l.entityType, l.entityId, l.details, l.createdAt.toString());
        }
    }

    @GetMapping("/activity")
    List<LogView> activity() {
        return logs.findTop100ByOrderByIdDesc().stream().map(LogView::of).toList();
    }
}
