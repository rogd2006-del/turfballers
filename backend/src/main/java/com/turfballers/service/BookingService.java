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
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every write takes the turf_settings row lock first. That serialises writers, and READ_COMMITTED
 * makes the clash check that follows see what the previous holder committed.
 */
@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class BookingService {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final LocalDate EARLIEST = LocalDate.of(2000, 1, 1);
    private static final LocalDate LATEST = LocalDate.of(2999, 12, 31);
    private static final int MAX_OPEN_REQUESTS = 3;

    private static final Map<BookingStatus, Set<BookingStatus>> ALLOWED = Map.of(
            BookingStatus.PENDING, Set.of(BookingStatus.CONFIRMED, BookingStatus.REJECTED, BookingStatus.CANCELLED),
            BookingStatus.CONFIRMED, Set.of(BookingStatus.COMPLETED, BookingStatus.CANCELLED),
            BookingStatus.COMPLETED, Set.of(),
            BookingStatus.CANCELLED, Set.of(),
            BookingStatus.REJECTED, Set.of());

    private final SecureRandom random = new SecureRandom();
    private final BookingRepository bookings;
    private final MemberRepository members;
    private final TurfSettingsRepository settings;
    private final Ledger ledger;
    private final Support support;
    private final Clock clock;

    BookingService(BookingRepository bookings, MemberRepository members, TurfSettingsRepository settings,
                   Ledger ledger, Support support, Clock clock) {
        this.bookings = bookings;
        this.members = members;
        this.settings = settings;
        this.ledger = ledger;
        this.support = support;
        this.clock = clock;
    }

    // ---- Admin ----

    @Transactional(readOnly = true)
    public PageResult<BookingView> search(String search, BookingStatus status, LocalDate from, LocalDate to,
                                          int page, int size) {
        Page<Booking> result = bookings.search(Support.term(search), status, from == null ? EARLIEST : from,
                to == null ? LATEST : to,
                Support.page(page, size, Sort.by(Sort.Direction.DESC, "bookingDate", "startTime", "id")));
        return new PageResult<>(ledger.views(result.getContent()), result.getNumber(), result.getTotalPages(),
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public BookingView get(Long id) {
        return ledger.view(require(id));
    }

    public BookingView create(Requests.BookingForm form) {
        TurfSettings turf = settings.lock();
        BookingStatus status = form.status() == null ? BookingStatus.CONFIRMED : form.status();
        if (status != BookingStatus.PENDING && status != BookingStatus.CONFIRMED) {
            throw ApiException.badRequest("A new booking must be pending or confirmed");
        }
        checkTimes(turf, form.date(), form.startTime(), form.endTime());

        Booking booking = new Booking();
        booking.member = resolveMember(form);
        booking.contactName = Support.blank(form.customerName()) != null
                ? form.customerName().trim() : booking.member.fullName;
        booking.source = BookingSource.ADMIN;
        booking.status = status;
        apply(booking, form, turf);
        if (status == BookingStatus.CONFIRMED) ensureFree(booking);
        booking.reference = newReference();
        bookings.save(booking);
        support.log("CREATE", "BOOKING", booking.id, describe(booking));
        return ledger.view(booking);
    }

    public BookingView update(Long id, Requests.BookingForm form) {
        TurfSettings turf = settings.lock();
        Booking booking = require(id);
        if (booking.status != BookingStatus.PENDING && booking.status != BookingStatus.CONFIRMED) {
            throw ApiException.conflict("A " + booking.status.name().toLowerCase() + " booking cannot be edited");
        }
        boolean moved = !booking.bookingDate.equals(form.date()) || !booking.startTime.equals(form.startTime())
                || !booking.endTime.equals(form.endTime());
        // Unchanged times stay valid even if the slot length was reconfigured since
        if (moved) checkTimes(turf, form.date(), form.startTime(), form.endTime());
        String before = describe(booking);
        if (form.memberId() != null) booking.member = resolveMember(form);
        if (Support.blank(form.customerName()) != null) booking.contactName = form.customerName().trim();
        apply(booking, form, turf);
        if (booking.status == BookingStatus.CONFIRMED) ensureFree(booking);
        Ledger.Totals paid = ledger.forBooking(id);
        if (booking.amount.compareTo(paid.net()) < 0) {
            throw ApiException.conflict("Amount cannot be less than the " + paid.net() + " already paid. Record a refund first.");
        }
        support.log("UPDATE", "BOOKING", id, "was " + before + " | now " + describe(booking));
        return ledger.view(booking, paid);
    }

    public BookingView changeStatus(Long id, BookingStatus next) {
        settings.lock();
        Booking booking = require(id);
        BookingStatus current = booking.status;
        if (!ALLOWED.get(current).contains(next)) {
            throw ApiException.conflict("Cannot change a " + current + " booking to " + next);
        }
        if (next == BookingStatus.CONFIRMED) ensureFree(booking);
        if (next == BookingStatus.COMPLETED && booking.bookingDate.isAfter(LocalDate.now(clock))) {
            throw ApiException.conflict("A future booking cannot be marked completed");
        }
        booking.status = next;
        support.log("STATUS", "BOOKING", id, current + " -> " + next);
        return ledger.view(booking);
    }

    // ---- Public portal ----

    @Transactional(readOnly = true)
    public PublicInfo publicInfo() {
        TurfSettings turf = turf();
        LocalDate today = LocalDate.now(clock);
        return new PublicInfo(turf.turfName, turf.slotMinutes, today, today.plusDays(turf.maxDaysAhead));
    }

    /** Only confirmed bookings block a slot; pending requests reserve nothing. */
    @Transactional(readOnly = true)
    public List<Slot> availability(LocalDate date) {
        TurfSettings turf = turf();
        LocalDate today = LocalDate.now(clock);
        if (date.isBefore(today) || date.isAfter(today.plusDays(turf.maxDaysAhead))) return List.of();
        LocalTime now = LocalTime.now(clock);
        var taken = bookings.findByBookingDateBetweenOrderByBookingDateAscStartTimeAsc(date, date).stream()
                .filter(b -> Ledger.billable(b.status)).toList();
        var slots = new java.util.ArrayList<Slot>();
        for (int m = minutes(turf.openTime); m + turf.slotMinutes <= minutes(turf.closeTime); m += turf.slotMinutes) {
            LocalTime start = LocalTime.ofSecondOfDay(m * 60L);
            LocalTime end = start.plusMinutes(turf.slotMinutes);
            boolean free = (!date.equals(today) || start.isAfter(now))
                    && taken.stream().noneMatch(b -> b.startTime.isBefore(end) && b.endTime.isAfter(start));
            slots.add(new Slot(start, end, price(turf, date, start, end), free));
        }
        return slots;
    }

    public PublicBookingView request(Requests.PublicBooking form) {
        TurfSettings turf = settings.lock();
        LocalDate today = LocalDate.now(clock);
        LocalTime start = form.startTime();
        LocalTime end = start.plusMinutes(turf.slotMinutes);
        if (form.date().isBefore(today) || (form.date().equals(today) && !start.isAfter(LocalTime.now(clock)))) {
            throw ApiException.badRequest("Please choose a future slot");
        }
        if (form.date().isAfter(today.plusDays(turf.maxDaysAhead))) {
            throw ApiException.badRequest("Bookings open " + turf.maxDaysAhead + " days ahead");
        }
        checkTimes(turf, form.date(), start, end);
        String phone = Support.phone(form.phone());
        if (bookings.countSameRequest(phone, form.date(), start) > 0) {
            throw ApiException.conflict("You have already requested this slot");
        }
        if (bookings.countOpenRequests(phone, today) >= MAX_OPEN_REQUESTS) {
            throw ApiException.conflict("You already have " + MAX_OPEN_REQUESTS + " requests waiting for approval");
        }
        if (bookings.countClashes(form.date(), start, end, null) > 0) {
            throw ApiException.conflict("That slot has just been booked. Please pick another.");
        }

        Booking booking = new Booking();
        booking.member = members.findByPhone(phone).orElseGet(() -> {
            String email = Support.email(form.email());
            if (email != null && members.findByEmail(email).isPresent()) email = null;
            return newMember(form.name().trim(), phone, email);
        });
        booking.contactName = form.name().trim();
        booking.bookingDate = form.date();
        booking.startTime = start;
        booking.endTime = end;
        booking.sport = "Football";
        booking.amount = price(turf, form.date(), start, end);
        booking.status = BookingStatus.PENDING;
        booking.source = BookingSource.PUBLIC;
        booking.reference = newReference();
        bookings.save(booking);
        support.log("REQUEST", "BOOKING", booking.id, describe(booking));
        return PublicBookingView.of(booking);
    }

    /** Reference and mobile number must both match; the two failures look identical. */
    @Transactional(readOnly = true)
    public PublicBookingView lookup(Requests.StatusLookup form) {
        String phone = Support.phone(form.phone());
        return bookings.findByReference(form.reference().trim().toUpperCase())
                .filter(b -> b.member.phone.equals(phone))
                .map(PublicBookingView::of)
                .orElseThrow(() -> ApiException.notFound("No booking matches that reference and mobile number"));
    }

    // ---- Helpers ----

    Booking require(Long id) {
        return bookings.findById(id).orElseThrow(() -> ApiException.notFound("Booking not found"));
    }

    private TurfSettings turf() {
        return settings.findById(1L).orElseThrow();
    }

    private void apply(Booking booking, Requests.BookingForm form, TurfSettings turf) {
        boolean timesChanged = booking.bookingDate == null || !booking.bookingDate.equals(form.date())
                || !booking.startTime.equals(form.startTime()) || !booking.endTime.equals(form.endTime());
        booking.bookingDate = form.date();
        booking.startTime = form.startTime();
        booking.endTime = form.endTime();
        booking.sport = Support.blank(form.sport()) == null ? "Football" : form.sport().trim();
        booking.notes = Support.blank(form.notes());
        if (form.amount() != null) booking.amount = form.amount();
        else if (timesChanged) booking.amount = price(turf, form.date(), form.startTime(), form.endTime());
    }

    private Member resolveMember(Requests.BookingForm form) {
        if (form.memberId() != null) {
            Member member = members.findById(form.memberId())
                    .orElseThrow(() -> ApiException.notFound("Member not found"));
            if (member.status == MemberStatus.INACTIVE) throw ApiException.conflict("This member is deactivated");
            return member;
        }
        if (Support.blank(form.customerName()) == null || Support.blank(form.phone()) == null) {
            throw ApiException.badRequest("Choose a member, or give the customer's name and mobile number");
        }
        String phone = Support.phone(form.phone());
        return members.findByPhone(phone).orElseGet(() -> newMember(form.customerName().trim(), phone, null));
    }

    private Member newMember(String name, String phone, String email) {
        Member member = new Member();
        member.fullName = name;
        member.phone = phone;
        member.email = email;
        member.registeredOn = LocalDate.now(clock);
        return members.save(member);
    }

    private void ensureFree(Booking b) {
        if (bookings.countClashes(b.bookingDate, b.startTime, b.endTime, b.id) > 0) {
            throw ApiException.conflict("The turf is already confirmed for part of that time");
        }
    }

    private static void checkTimes(TurfSettings turf, LocalDate date, LocalTime start, LocalTime end) {
        if (!end.isAfter(start)) throw ApiException.badRequest("End time must be after start time");
        if (start.isBefore(turf.openTime) || end.isAfter(turf.closeTime)) {
            throw ApiException.badRequest("The turf is open " + turf.openTime + " to " + turf.closeTime);
        }
        if ((minutes(start) - minutes(turf.openTime)) % turf.slotMinutes != 0
                || (minutes(end) - minutes(start)) % turf.slotMinutes != 0
                || start.getSecond() != 0 || end.getSecond() != 0) {
            throw ApiException.badRequest("Bookings use " + turf.slotMinutes + "-minute slots starting at " + turf.openTime);
        }
    }

    private static int minutes(LocalTime t) {
        return t.getHour() * 60 + t.getMinute();
    }

    /** Hourly rate by the slot's start: weekend, else evening peak, else weekday. */
    static BigDecimal price(TurfSettings turf, LocalDate date, LocalTime start, LocalTime end) {
        boolean weekend = date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY;
        BigDecimal total = BigDecimal.ZERO;
        for (int m = minutes(start); m < minutes(end); m += turf.slotMinutes) {
            BigDecimal rate = weekend ? turf.weekendRate
                    : m >= minutes(turf.peakStart) ? turf.peakRate : turf.weekdayRate;
            total = total.add(rate.multiply(BigDecimal.valueOf(Math.min(turf.slotMinutes, minutes(end) - m))));
        }
        return total.divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
    }

    private String newReference() {
        String reference;
        do {
            StringBuilder s = new StringBuilder("TB-");
            for (int i = 0; i < 8; i++) s.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            reference = s.toString();
        } while (bookings.existsByReference(reference));
        return reference;
    }

    private static String describe(Booking b) {
        return b.reference + " " + b.bookingDate + " " + b.startTime + "-" + b.endTime + " " + b.amount + " " + b.status;
    }
}
