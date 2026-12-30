package com.turfballers.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Append-only ledger row. */
@Entity
@Table(name = "payments")
public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    @ManyToOne(optional = false) @JoinColumn(name = "booking_id") public Booking booking;
    @Enumerated(EnumType.STRING) public Enums.PaymentType type;
    public BigDecimal amount;
    @Enumerated(EnumType.STRING) public Enums.PaymentMethod method;
    @Column(name = "paid_on") public LocalDate paidOn;
    @Column(name = "reference_number") public String referenceNumber;
    public String notes;
    @Column(name = "created_at", updatable = false) public LocalDateTime createdAt = LocalDateTime.now();
}
