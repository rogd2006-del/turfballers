package com.turfballers.dto;

import com.turfballers.entity.Enums.*;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

/** Request bodies. Phone numbers are normalised and checked in the services. */
public final class Requests {
    private Requests() {}

    public record Login(@NotBlank @Email @Size(max = 190) String email, @NotBlank @Size(max = 100) String password) {}

    public record ChangePassword(@NotBlank String currentPassword, @NotBlank @Size(min = 12, max = 72) String newPassword) {}

    public record MemberForm(@NotBlank @Size(max = 100) String fullName, @NotBlank @Size(max = 25) String phone,
                             @Email @Size(max = 190) String email, MembershipPlan membershipPlan,
                             MemberStatus status, @Size(max = 500) String notes) {}

    /** Either memberId, or customerName + phone to find or create the member. amount may be left out. */
    public record BookingForm(Long memberId, @Size(max = 100) String customerName, @Size(max = 25) String phone,
                              @NotNull LocalDate date, @NotNull LocalTime startTime, @NotNull LocalTime endTime,
                              @Size(max = 40) String sport,
                              @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal amount,
                              BookingStatus status, @Size(max = 500) String notes) {}

    public record StatusChange(@NotNull BookingStatus status) {}

    public record PaymentForm(@NotNull Long bookingId, PaymentType type,
                              @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal amount,
                              @NotNull PaymentMethod method, LocalDate paidOn,
                              @Size(max = 100) String referenceNumber, @Size(max = 500) String notes) {}

    public record AttendanceForm(@NotNull Long bookingId, @NotNull AttendanceStatus status, @Size(max = 500) String notes) {}

    public record ExpenseForm(@NotBlank @Size(max = 200) String description,
                              @NotNull @DecimalMin("0.01") @Digits(integer = 8, fraction = 2) BigDecimal amount,
                              @NotNull LocalDate date, @NotNull ExpenseCategory category,
                              @NotNull PaymentMethod paymentMethod, @Size(max = 500) String notes) {}

    public record VoidExpense(@Size(max = 200) String reason) {}

    public record SettingsForm(@NotBlank @Size(max = 100) String turfName, @NotNull LocalTime openTime,
                               @NotNull LocalTime closeTime, @Min(15) @Max(240) int slotMinutes,
                               @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal weekdayRate,
                               @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal peakRate,
                               @NotNull @DecimalMin("0.00") @Digits(integer = 8, fraction = 2) BigDecimal weekendRate,
                               @NotNull LocalTime peakStart, @Min(1) @Max(365) int maxDaysAhead) {}

    /** website is a honeypot: people never see the field, so only bots fill it. */
    public record PublicBooking(@NotBlank @Size(min = 2, max = 100) String name, @NotBlank @Size(max = 25) String phone,
                                @Email @Size(max = 190) String email, @NotNull LocalDate date,
                                @NotNull LocalTime startTime, String website) {}

    public record StatusLookup(@NotBlank @Size(max = 16) String reference, @NotBlank @Size(max = 25) String phone) {}
}
