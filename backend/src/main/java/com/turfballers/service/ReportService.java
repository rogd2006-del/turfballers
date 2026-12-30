package com.turfballers.service;

import com.turfballers.dto.Responses.*;
import com.turfballers.entity.*;
import com.turfballers.entity.Enums.*;
import com.turfballers.exception.ApiException;
import com.turfballers.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.function.Function;

/**
 * Dashboard and period reports, all computed from rows. One turf produces at most a few thousand
 * bookings a year, so totals are summed here rather than in separate SQL per figure.
 * Net income is cash based: money collected (less refunds) minus expenses.
 */
@Service
@Transactional(readOnly = true)
public class ReportService {
    private static final LocalDate EARLIEST = LocalDate.of(2000, 1, 1);
    private static final LocalDate LATEST = LocalDate.of(2999, 12, 31);

    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final ExpenseRepository expenses;
    private final AttendanceRepository attendance;
    private final MemberRepository members;
    private final Ledger ledger;
    private final Clock clock;

    ReportService(BookingRepository bookings, PaymentRepository payments, ExpenseRepository expenses,
                  AttendanceRepository attendance, MemberRepository members, Ledger ledger, Clock clock) {
        this.bookings = bookings;
        this.payments = payments;
        this.expenses = expenses;
        this.attendance = attendance;
        this.members = members;
        this.ledger = ledger;
        this.clock = clock;
    }

    public Dashboard dashboard() {
        LocalDate today = LocalDate.now(clock);
        var all = ledger.views(bookings.findByBookingDateBetweenOrderByBookingDateAscStartTimeAsc(EARLIEST, LATEST));
        var paid = payments.findByPaidOnBetweenOrderByPaidOnAscIdAsc(EARLIEST, LATEST);
        var spent = expenses.findByVoidedFalseAndExpenseDateBetweenOrderByExpenseDateAsc(EARLIEST, LATEST);
        var marks = attendance.findByAttendanceDateBetweenOrderByAttendanceDateDescIdDesc(EARLIEST, LATEST);

        BigDecimal collected = Ledger.total(paid).net();
        BigDecimal totalExpenses = sum(spent, e -> e.amount);
        long present = marks.stream().filter(a -> a.status == AttendanceStatus.PRESENT).count();
        long absent = marks.size() - present;

        List<Point> dailyRevenue = new ArrayList<>(), dailyExpenses = new ArrayList<>(), trend = new ArrayList<>();
        DateTimeFormatter day = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH);
        for (int i = 13; i >= 0; i--) {
            LocalDate d = today.minusDays(i);
            dailyRevenue.add(new Point(d.format(day), netPaid(paid, d, d)));
            dailyExpenses.add(new Point(d.format(day), spentBetween(spent, d, d)));
            trend.add(new Point(d.format(day), BigDecimal.valueOf(all.stream()
                    .filter(b -> b.date().equals(d) && Ledger.billable(b.status())).count())));
        }
        List<Point> monthlyRevenue = new ArrayList<>(), monthlyExpenses = new ArrayList<>();
        DateTimeFormatter month = DateTimeFormatter.ofPattern("MMM yy", Locale.ENGLISH);
        for (int i = 5; i >= 0; i--) {
            YearMonth m = YearMonth.from(today).minusMonths(i);
            monthlyRevenue.add(new Point(m.format(month), netPaid(paid, m.atDay(1), m.atEndOfMonth())));
            monthlyExpenses.add(new Point(m.format(month), spentBetween(spent, m.atDay(1), m.atEndOfMonth())));
        }
        List<Point> methods = new ArrayList<>();
        for (PaymentMethod method : PaymentMethod.values()) {
            BigDecimal value = Ledger.total(paid.stream().filter(p -> p.method == method).toList()).net();
            if (value.signum() != 0) methods.add(new Point(method.name(), value));
        }

        return new Dashboard(
                members.count(), members.countByStatus(MemberStatus.ACTIVE), all.size(),
                bookings.countByBookingDateAndStatusIn(today,
                        List.of(BookingStatus.CONFIRMED, BookingStatus.COMPLETED, BookingStatus.PENDING)),
                bookings.countUpcoming(today, LocalTime.now(clock)),
                bookings.countByStatus(BookingStatus.COMPLETED),
                bookings.countByStatus(BookingStatus.CANCELLED),
                bookings.countByStatus(BookingStatus.PENDING),
                sum(all.stream().filter(b -> Ledger.billable(b.status())).toList(), BookingView::amount),
                collected, sum(all, BookingView::balance), totalExpenses, collected.subtract(totalExpenses),
                present, absent, marks.isEmpty() ? 0 : (int) Math.round(present * 100.0 / marks.size()),
                dailyRevenue, dailyExpenses, monthlyRevenue, monthlyExpenses, trend, methods,
                ledger.views(bookings.findTop6ByOrderByCreatedAtDesc()));
    }

    /** daily = that day, weekly = Monday to Sunday around it, monthly = its calendar month. */
    public Report report(String period, LocalDate date) {
        LocalDate anchor = date == null ? LocalDate.now(clock) : date;
        LocalDate from, to;
        switch (period) {
            case "daily" -> from = to = anchor;
            case "weekly" -> {
                from = anchor.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                to = from.plusDays(6);
            }
            case "monthly" -> {
                from = anchor.withDayOfMonth(1);
                to = anchor.with(TemporalAdjusters.lastDayOfMonth());
            }
            default -> throw ApiException.notFound("Unknown report: use daily, weekly or monthly");
        }
        var list = ledger.views(bookings.findByBookingDateBetweenOrderByBookingDateAscStartTimeAsc(from, to));
        var paid = payments.findByPaidOnBetweenOrderByPaidOnAscIdAsc(from, to);
        var spent = expenses.findByVoidedFalseAndExpenseDateBetweenOrderByExpenseDateAsc(from, to);
        var marks = attendance.findByAttendanceDateBetweenOrderByAttendanceDateDescIdDesc(from, to);

        BigDecimal collected = Ledger.total(paid).net();
        BigDecimal cost = sum(spent, e -> e.amount);
        long present = marks.stream().filter(a -> a.status == AttendanceStatus.PRESENT).count();
        return new Report(period, from, to, list.size(),
                sum(list.stream().filter(b -> Ledger.billable(b.status())).toList(), BookingView::amount),
                collected, sum(list, BookingView::balance), cost, collected.subtract(cost),
                present, marks.size() - present,
                list.stream().filter(b -> b.status() == BookingStatus.CANCELLED).count(),
                list, paid.stream().map(PaymentView::of).toList(), spent.stream().map(ExpenseView::of).toList());
    }

    private static <T> BigDecimal sum(List<T> rows, Function<T, BigDecimal> value) {
        return rows.stream().map(value).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal netPaid(List<Payment> rows, LocalDate from, LocalDate to) {
        return Ledger.total(rows.stream().filter(p -> !p.paidOn.isBefore(from) && !p.paidOn.isAfter(to)).toList()).net();
    }

    private static BigDecimal spentBetween(List<Expense> rows, LocalDate from, LocalDate to) {
        return sum(rows.stream().filter(e -> !e.expenseDate.isBefore(from) && !e.expenseDate.isAfter(to)).toList(),
                e -> e.amount);
    }
}
