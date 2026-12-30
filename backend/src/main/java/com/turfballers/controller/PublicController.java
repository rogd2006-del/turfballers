package com.turfballers.controller;

import com.turfballers.dto.Requests;
import com.turfballers.dto.Responses.*;
import com.turfballers.exception.ApiException;
import com.turfballers.security.RateLimiter;
import com.turfballers.service.BookingService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** The only endpoints open without signing in. */
@RestController
@RequestMapping("/api/public")
public class PublicController {
    private final BookingService bookings;
    private final RateLimiter limiter;
    private final int bookingLimit;
    private final int statusLimit;

    PublicController(BookingService bookings, RateLimiter limiter,
                     @Value("${app.rate-limit.public-booking}") int bookingLimit,
                     @Value("${app.rate-limit.public-status}") int statusLimit) {
        this.bookings = bookings;
        this.limiter = limiter;
        this.bookingLimit = bookingLimit;
        this.statusLimit = statusLimit;
    }

    @GetMapping("/info")
    PublicInfo info() {
        return bookings.publicInfo();
    }

    @GetMapping("/availability")
    List<Slot> availability(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return bookings.availability(date);
    }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    PublicBookingView book(@Valid @RequestBody Requests.PublicBooking body, HttpServletRequest request) {
        limiter.check("book", request.getRemoteAddr(), bookingLimit);
        if (body.website() != null && !body.website().isBlank()) {
            throw ApiException.badRequest("Request rejected");
        }
        return bookings.request(body);
    }

    /** POST, so the mobile number never appears in a URL or access log. */
    @PostMapping("/bookings/status")
    PublicBookingView status(@Valid @RequestBody Requests.StatusLookup body, HttpServletRequest request) {
        limiter.check("status", request.getRemoteAddr(), statusLimit);
        return bookings.lookup(body);
    }
}
