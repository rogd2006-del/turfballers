package com.turfballers.entity;

public final class Enums {
    private Enums() {}

    public enum MemberStatus { ACTIVE, INACTIVE }

    public enum MembershipPlan { BASIC, STANDARD, VIP }

    public enum BookingStatus { PENDING, CONFIRMED, COMPLETED, CANCELLED, REJECTED }

    public enum BookingSource { ADMIN, PUBLIC }

    /** Always derived from the payment rows, never stored. */
    public enum PaymentStatus { UNPAID, PARTIALLY_PAID, PAID, REFUNDED }

    public enum PaymentType { PAYMENT, REFUND }

    public enum PaymentMethod { CASH, UPI, CARD, BANK_TRANSFER, OTHER }

    public enum AttendanceStatus { PRESENT, ABSENT }

    public enum ExpenseCategory { MAINTENANCE, ELECTRICITY, WATER, SALARY, RENT, EQUIPMENT, MARKETING, OTHER }
}
