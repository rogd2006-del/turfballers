package com.turfballers.backend.controller;

import com.turfballers.backend.dto.BookingRequestDto;
import com.turfballers.backend.dto.BookingResponseDto;
import com.turfballers.backend.model.User;
import com.turfballers.backend.service.BookingService;
import com.turfballers.backend.service.PlayerService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Booking REST controller - create, update, cancel, and view bookings.
 */
@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {

    private final BookingService bookingService;
    private final PlayerService playerService;

    @GetMapping
    public ResponseEntity<Page<BookingResponseDto>> getBookings(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @AuthenticationPrincipal User user) {
        if (PlayerService.isPlayer(user)) return ResponseEntity.ok(playerService.bookings(user, page, size));
        return ResponseEntity.ok(bookingService.getBookings(page, size));
    }

    @GetMapping("/calendar")
    public ResponseEntity<List<BookingResponseDto>> getCalendarBookings(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @AuthenticationPrincipal User user) {
        if (PlayerService.isPlayer(user)) return ResponseEntity.ok(playerService.calendar(user, start, end));
        return ResponseEntity.ok(bookingService.getBookingsByDateRange(start, end));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BookingResponseDto> getBookingById(@PathVariable Long id, @AuthenticationPrincipal User user) {
        if (PlayerService.isPlayer(user)) return ResponseEntity.ok(playerService.booking(user, id));
        return ResponseEntity.ok(bookingService.getBookingById(id));
    }

    @PostMapping
    public ResponseEntity<BookingResponseDto> createBooking(@Valid @RequestBody BookingRequestDto dto, @AuthenticationPrincipal User user) {
        if (PlayerService.isPlayer(user)) {
            return ResponseEntity.status(HttpStatus.CREATED).body(playerService.book(user, dto));
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.createBooking(dto));
    }

    @PutMapping("/{id}")
    public ResponseEntity<BookingResponseDto> updateBooking(
            @PathVariable Long id,
            @Valid @RequestBody BookingRequestDto dto) {
        return ResponseEntity.ok(bookingService.updateBooking(id, dto));
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<BookingResponseDto> cancelBooking(@PathVariable Long id, @AuthenticationPrincipal User user) {
        if (PlayerService.isPlayer(user)) return ResponseEntity.ok(playerService.cancel(user, id));
        return ResponseEntity.ok(bookingService.cancelBooking(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteBooking(@PathVariable Long id) {
        bookingService.deleteBooking(id);
        return ResponseEntity.noContent().build();
    }
}
