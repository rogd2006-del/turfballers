package com.turfballers.service;

import com.turfballers.dto.Requests;
import com.turfballers.dto.Responses.*;
import com.turfballers.entity.*;
import com.turfballers.entity.Enums.*;
import com.turfballers.exception.ApiException;
import com.turfballers.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class PaymentService {
    private final PaymentRepository payments;
    private final BookingService bookings;
    private final TurfSettingsRepository settings;
    private final Ledger ledger;
    private final Support support;
    private final Clock clock;

    PaymentService(PaymentRepository payments, BookingService bookings, TurfSettingsRepository settings,
                   Ledger ledger, Support support, Clock clock) {
        this.payments = payments;
        this.bookings = bookings;
        this.settings = settings;
        this.ledger = ledger;
        this.support = support;
        this.clock = clock;
    }

    public BookingView record(Requests.PaymentForm form) {
        // Same lock as booking writes, so two payments cannot both pass the balance check
        settings.lock();
        Booking booking = bookings.require(form.bookingId());
        PaymentType type = form.type() == null ? PaymentType.PAYMENT : form.type();
        Ledger.Totals before = ledger.forBooking(booking.id);
        BigDecimal amount = form.amount();
        if (type == PaymentType.PAYMENT) {
            if (booking.status == BookingStatus.CANCELLED || booking.status == BookingStatus.REJECTED) {
                throw ApiException.conflict("Payments cannot be added to a " + booking.status.name().toLowerCase() + " booking");
            }
            BigDecimal due = booking.amount.subtract(before.net());
            if (amount.compareTo(due) > 0) {
                throw ApiException.conflict("Payment exceeds the balance of " + due.max(BigDecimal.ZERO));
            }
        } else if (amount.compareTo(before.net()) > 0) {
            throw ApiException.conflict("Refund exceeds the " + before.net() + " collected on this booking");
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate paidOn = form.paidOn() == null ? today : form.paidOn();
        if (paidOn.isAfter(today)) throw ApiException.badRequest("Payment date cannot be in the future");

        Payment payment = new Payment();
        payment.booking = booking;
        payment.type = type;
        payment.amount = amount;
        payment.method = form.method();
        payment.paidOn = paidOn;
        payment.referenceNumber = Support.blank(form.referenceNumber());
        payment.notes = Support.blank(form.notes());
        payments.save(payment);
        support.log(type.name(), "PAYMENT", payment.id, booking.reference + " " + amount + " " + form.method());
        return ledger.view(booking);
    }

    @Transactional(readOnly = true)
    public PageResult<PaymentView> search(String search, PaymentMethod method, int page, int size) {
        Page<Payment> result = payments.search(Support.term(search), method,
                Support.page(page, size, Sort.by(Sort.Direction.DESC, "paidOn", "id")));
        return new PageResult<>(result.map(PaymentView::of).getContent(), result.getNumber(),
                result.getTotalPages(), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public List<PaymentView> forBooking(Long bookingId) {
        bookings.require(bookingId);
        return payments.findByBookingIdOrderByPaidOnAscIdAsc(bookingId).stream().map(PaymentView::of).toList();
    }

    @Transactional(readOnly = true)
    public Receipt receipt(Long paymentId) {
        Payment payment = payments.findById(paymentId).orElseThrow(() -> ApiException.notFound("Payment not found"));
        return new Receipt(settings.findById(1L).orElseThrow().turfName, PaymentView.of(payment),
                ledger.view(payment.booking));
    }
}
