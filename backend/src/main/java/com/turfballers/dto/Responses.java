package com.turfballers.dto;

import com.turfballers.entity.*;
import com.turfballers.entity.Enums.*;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;

public final class Responses {
    private Responses() {}

    public record PageResult<T>(List<T> content, int page, int totalPages, long totalElements) {}

    public record Me(String email, String fullName) {}

    public record Session(String token, Me admin) {}

    public record MemberView(Long id, String fullName, String phone, String email, MembershipPlan membershipPlan,
                             MemberStatus status, String notes, LocalDate registeredOn) {
        public static MemberView of(Member m) {
            return new MemberView(m.id, m.fullName, m.phone, m.email, m.membershipPlan, m.status, m.notes, m.registeredOn);
        }
    }

    public record BookingView(Long id, String reference, Long memberId, String memberName, String contactName,
                              String phone, LocalDate date, LocalTime startTime, LocalTime endTime,
                              long durationMinutes, String sport, BigDecimal amount, BigDecimal paid,
                              BigDecimal balance, BookingStatus status, PaymentStatus paymentStatus,
                              BookingSource source, String notes) {}

    public record PaymentView(Long id, Long bookingId, String bookingReference, String memberName,
                              PaymentType type, BigDecimal amount, PaymentMethod method, LocalDate paidOn,
                              String referenceNumber, String notes) {
        public static PaymentView of(Payment p) {
            return new PaymentView(p.id, p.booking.id, p.booking.reference, p.booking.member.fullName, p.type,
                    p.amount, p.method, p.paidOn, p.referenceNumber, p.notes);
        }
    }

    public record Receipt(String turfName, PaymentView payment, BookingView booking) {}

    public record MemberDetail(MemberView member, List<BookingView> bookings, List<PaymentView> payments,
                               BigDecimal totalPaid, BigDecimal outstanding) {}

    public record AttendanceView(Long id, Long bookingId, String bookingReference, String memberName,
                                 LocalDate date, LocalTime startTime, AttendanceStatus status, String notes) {
        public static AttendanceView of(Attendance a) {
            return new AttendanceView(a.id, a.booking.id, a.booking.reference, a.booking.member.fullName,
                    a.attendanceDate, a.booking.startTime, a.status, a.notes);
        }
    }

    public record ExpenseView(Long id, String description, BigDecimal amount, LocalDate date, ExpenseCategory category,
                              PaymentMethod paymentMethod, String notes, boolean voided, String voidReason) {
        public static ExpenseView of(Expense e) {
            return new ExpenseView(e.id, e.description, e.amount, e.expenseDate, e.category, e.paymentMethod,
                    e.notes, e.voided, e.voidReason);
        }
    }

    public record SettingsView(String turfName, LocalTime openTime, LocalTime closeTime, int slotMinutes,
                               BigDecimal weekdayRate, BigDecimal peakRate, BigDecimal weekendRate,
                               LocalTime peakStart, int maxDaysAhead) {
        public static SettingsView of(TurfSettings s) {
            return new SettingsView(s.turfName, s.openTime, s.closeTime, s.slotMinutes, s.weekdayRate, s.peakRate,
                    s.weekendRate, s.peakStart, s.maxDaysAhead);
        }
    }

    // ---- Public portal: nothing about other customers or money taken ----
    public record PublicInfo(String turfName, int slotMinutes, LocalDate today, LocalDate lastDate) {}

    public record Slot(LocalTime startTime, LocalTime endTime, BigDecimal price, boolean available) {}

    public record PublicBookingView(String reference, BookingStatus status, LocalDate date,
                                    LocalTime startTime, LocalTime endTime, BigDecimal amount) {
        public static PublicBookingView of(Booking b) {
            return new PublicBookingView(b.reference, b.status, b.bookingDate, b.startTime, b.endTime, b.amount);
        }
    }

    public record Point(String label, BigDecimal value) {}

    public record Dashboard(long totalMembers, long activeMembers, long totalBookings, long todayBookings,
                            long upcomingBookings, long completedBookings, long cancelledBookings, long pendingRequests,
                            BigDecimal totalBookingValue, BigDecimal amountCollected, BigDecimal pendingPayments,
                            BigDecimal totalExpenses, BigDecimal netIncome, long attendancePresent,
                            long attendanceAbsent, int attendanceRate,
                            List<Point> dailyRevenue, List<Point> dailyExpenses, List<Point> monthlyRevenue,
                            List<Point> monthlyExpenses, List<Point> bookingTrend, List<Point> paymentMethods,
                            List<BookingView> recentBookings) {}

    public record Report(String period, LocalDate from, LocalDate to, long bookings, BigDecimal bookingValue,
                         BigDecimal amountCollected, BigDecimal pendingPayments, BigDecimal expenses,
                         BigDecimal netIncome, long present, long absent, long cancellations,
                         List<BookingView> bookingList, List<PaymentView> paymentList, List<ExpenseView> expenseList) {}
}
