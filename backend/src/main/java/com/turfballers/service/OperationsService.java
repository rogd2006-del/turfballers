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
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Attendance, expenses and turf settings. */
@Service
@Transactional
public class OperationsService {
    private static final LocalDate EARLIEST = LocalDate.of(2000, 1, 1);
    private static final LocalDate LATEST = LocalDate.of(2999, 12, 31);

    private final AttendanceRepository attendance;
    private final ExpenseRepository expenses;
    private final TurfSettingsRepository settings;
    private final BookingService bookings;
    private final Support support;
    private final Clock clock;

    OperationsService(AttendanceRepository attendance, ExpenseRepository expenses, TurfSettingsRepository settings,
                      BookingService bookings, Support support, Clock clock) {
        this.attendance = attendance;
        this.expenses = expenses;
        this.settings = settings;
        this.bookings = bookings;
        this.support = support;
        this.clock = clock;
    }

    // ---- Attendance ----

    public AttendanceView mark(Requests.AttendanceForm form) {
        Booking booking = bookings.require(form.bookingId());
        if (!Ledger.billable(booking.status)) {
            throw ApiException.conflict("Attendance is only for confirmed or completed bookings");
        }
        if (booking.bookingDate.isAfter(LocalDate.now(clock))) {
            throw ApiException.conflict("Attendance cannot be marked before the booking date");
        }
        if (attendance.existsByBookingId(booking.id)) {
            throw ApiException.conflict("Attendance is already recorded for this booking");
        }
        Attendance record = new Attendance();
        record.booking = booking;
        record.attendanceDate = booking.bookingDate;
        record.status = form.status();
        record.notes = Support.blank(form.notes());
        attendance.save(record);
        support.log("MARK", "ATTENDANCE", record.id, booking.reference + " " + form.status());
        return AttendanceView.of(record);
    }

    public AttendanceView correct(Long id, Requests.AttendanceForm form) {
        Attendance record = attendance.findById(id).orElseThrow(() -> ApiException.notFound("Attendance not found"));
        AttendanceStatus before = record.status;
        record.status = form.status();
        record.notes = Support.blank(form.notes());
        support.log("CORRECT", "ATTENDANCE", id, before + " -> " + record.status);
        return AttendanceView.of(record);
    }

    @Transactional(readOnly = true)
    public List<AttendanceView> attendance(LocalDate from, LocalDate to) {
        return attendance.findByAttendanceDateBetweenOrderByAttendanceDateDescIdDesc(
                        from == null ? EARLIEST : from, to == null ? LATEST : to)
                .stream().map(AttendanceView::of).toList();
    }

    // ---- Expenses ----

    @Transactional(readOnly = true)
    public PageResult<ExpenseView> expenses(String search, ExpenseCategory category, LocalDate from, LocalDate to,
                                            boolean includeVoided, int page, int size) {
        Page<Expense> result = expenses.search(Support.term(search), category, from == null ? EARLIEST : from,
                to == null ? LATEST : to, includeVoided,
                Support.page(page, size, Sort.by(Sort.Direction.DESC, "expenseDate", "id")));
        return new PageResult<>(result.map(ExpenseView::of).getContent(), result.getNumber(),
                result.getTotalPages(), result.getTotalElements());
    }

    public ExpenseView addExpense(Requests.ExpenseForm form) {
        Expense expense = new Expense();
        apply(expense, form);
        expenses.save(expense);
        support.log("CREATE", "EXPENSE", expense.id, describe(expense));
        return ExpenseView.of(expense);
    }

    public ExpenseView updateExpense(Long id, Requests.ExpenseForm form) {
        Expense expense = requireLive(id);
        String before = describe(expense);
        apply(expense, form);
        support.log("UPDATE", "EXPENSE", id, "was " + before + " | now " + describe(expense));
        return ExpenseView.of(expense);
    }

    /** Voided, not deleted: the row stays for audit and drops out of totals. */
    public void voidExpense(Long id, String reason) {
        Expense expense = requireLive(id);
        expense.voided = true;
        expense.voidReason = Support.blank(reason);
        support.log("VOID", "EXPENSE", id, describe(expense) + " reason: " + expense.voidReason);
    }

    private Expense requireLive(Long id) {
        Expense expense = expenses.findById(id).orElseThrow(() -> ApiException.notFound("Expense not found"));
        if (expense.voided) throw ApiException.conflict("This expense has been voided");
        return expense;
    }

    private void apply(Expense expense, Requests.ExpenseForm form) {
        if (form.date().isAfter(LocalDate.now(clock))) throw ApiException.badRequest("Expense date cannot be in the future");
        expense.description = form.description().trim();
        expense.amount = form.amount();
        expense.expenseDate = form.date();
        expense.category = form.category();
        expense.paymentMethod = form.paymentMethod();
        expense.notes = Support.blank(form.notes());
    }

    private static String describe(Expense e) {
        return e.description + " " + e.amount + " " + e.expenseDate + " " + e.category + " " + e.paymentMethod;
    }

    // ---- Settings ----

    @Transactional(readOnly = true)
    public SettingsView settings() {
        return SettingsView.of(settings.findById(1L).orElseThrow());
    }

    public SettingsView updateSettings(Requests.SettingsForm form) {
        if (!form.closeTime().isAfter(form.openTime().plusMinutes(form.slotMinutes() - 1L))) {
            throw ApiException.badRequest("Closing time must leave room for at least one slot");
        }
        TurfSettings s = settings.lock();
        s.turfName = form.turfName().trim();
        s.openTime = form.openTime();
        s.closeTime = form.closeTime();
        s.slotMinutes = form.slotMinutes();
        s.weekdayRate = form.weekdayRate();
        s.peakRate = form.peakRate();
        s.weekendRate = form.weekendRate();
        s.peakStart = form.peakStart();
        s.maxDaysAhead = form.maxDaysAhead();
        s.updatedAt = LocalDateTime.now();
        support.log("UPDATE", "SETTINGS", 1L, SettingsView.of(s).toString());
        return SettingsView.of(s);
    }
}
