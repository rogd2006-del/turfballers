package com.turfballers.controller;

import com.turfballers.dto.Requests;
import com.turfballers.dto.Responses.*;
import com.turfballers.entity.Enums.PaymentMethod;
import com.turfballers.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** No update or delete: corrections are recorded as refunds. */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {
    private final PaymentService payments;

    PaymentController(PaymentService payments) {
        this.payments = payments;
    }

    @GetMapping
    PageResult<PaymentView> search(@RequestParam(required = false) String search,
                                   @RequestParam(required = false) PaymentMethod method,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "20") int size) {
        return payments.search(search, method, page, size);
    }

    @GetMapping("/booking/{bookingId}")
    List<PaymentView> forBooking(@PathVariable Long bookingId) {
        return payments.forBooking(bookingId);
    }

    @GetMapping("/{id}/receipt")
    Receipt receipt(@PathVariable Long id) {
        return payments.receipt(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    BookingView record(@Valid @RequestBody Requests.PaymentForm body) {
        return payments.record(body);
    }
}
