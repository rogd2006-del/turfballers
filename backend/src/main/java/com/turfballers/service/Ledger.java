package com.turfballers.service;

import com.turfballers.dto.Responses.BookingView;
import com.turfballers.entity.*;
import com.turfballers.entity.Enums.*;
import com.turfballers.repository.PaymentRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/** The one place that turns payment rows into paid, balance and payment status. */
@Component
public class Ledger {
    public record Totals(BigDecimal received, BigDecimal refunded) {
        public static final Totals NONE = new Totals(BigDecimal.ZERO, BigDecimal.ZERO);

        public BigDecimal net() {
            return received.subtract(refunded);
        }
    }

    private final PaymentRepository payments;

    Ledger(PaymentRepository payments) {
        this.payments = payments;
    }

    public static Totals total(Collection<Payment> rows) {
        BigDecimal in = BigDecimal.ZERO, out = BigDecimal.ZERO;
        for (Payment p : rows) {
            if (p.type == PaymentType.REFUND) out = out.add(p.amount);
            else in = in.add(p.amount);
        }
        return new Totals(in, out);
    }

    public Totals forBooking(Long bookingId) {
        return total(payments.findByBookingIdOrderByPaidOnAscIdAsc(bookingId));
    }

    public static boolean billable(BookingStatus s) {
        return s == BookingStatus.CONFIRMED || s == BookingStatus.COMPLETED;
    }

    /** Money still owed. Requests, cancellations and rejections owe nothing. */
    public static BigDecimal balance(Booking b, Totals t) {
        return billable(b.status) ? b.amount.subtract(t.net()).max(BigDecimal.ZERO) : BigDecimal.ZERO;
    }

    public static PaymentStatus status(Booking b, Totals t) {
        if (t.net().signum() <= 0) return t.refunded().signum() > 0 ? PaymentStatus.REFUNDED : PaymentStatus.UNPAID;
        return t.net().compareTo(b.amount) >= 0 ? PaymentStatus.PAID : PaymentStatus.PARTIALLY_PAID;
    }

    public static BookingView view(Booking b, Totals t) {
        return new BookingView(b.id, b.reference, b.member.id, b.member.fullName, b.contactName, b.member.phone,
                b.bookingDate, b.startTime, b.endTime, Duration.between(b.startTime, b.endTime).toMinutes(), b.sport,
                b.amount, t.net(), balance(b, t), b.status, status(b, t), b.source, b.notes);
    }

    public BookingView view(Booking b) {
        return view(b, forBooking(b.id));
    }

    public List<BookingView> views(List<Booking> bookings) {
        if (bookings.isEmpty()) return List.of();
        Map<Long, List<Payment>> byBooking = payments.findByBookingIdIn(bookings.stream().map(b -> b.id).toList())
                .stream().collect(Collectors.groupingBy(p -> p.booking.getId()));
        return bookings.stream().map(b -> view(b, total(byBooking.getOrDefault(b.id, List.of())))).toList();
    }
}
