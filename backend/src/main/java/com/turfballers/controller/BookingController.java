package com.turfballers.controller;

import com.turfballers.dto.Requests;
import com.turfballers.dto.Responses.*;
import com.turfballers.entity.Enums.BookingStatus;
import com.turfballers.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {
    private final BookingService bookings;

    BookingController(BookingService bookings) {
        this.bookings = bookings;
    }

    @GetMapping
    PageResult<BookingView> search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return bookings.search(search, status, from, to, page, size);
    }

    @GetMapping("/{id}")
    BookingView get(@PathVariable Long id) {
        return bookings.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    BookingView create(@Valid @RequestBody Requests.BookingForm body) {
        return bookings.create(body);
    }

    @PutMapping("/{id}")
    BookingView update(@PathVariable Long id, @Valid @RequestBody Requests.BookingForm body) {
        return bookings.update(id, body);
    }

    @PutMapping("/{id}/status")
    BookingView status(@PathVariable Long id, @Valid @RequestBody Requests.StatusChange body) {
        return bookings.changeStatus(id, body.status());
    }
}
