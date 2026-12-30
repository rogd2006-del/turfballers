package com.turfballers.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

@Entity
@Table(name = "bookings")
public class Booking extends Base {
    public String reference;
    // Eager on purpose: these entities expose fields, and reading a field on a lazy proxy returns null
    @ManyToOne(optional = false) @JoinColumn(name = "member_id") public Member member;
    /** Name given when booking; a public request never overwrites the member record. */
    @Column(name = "contact_name") public String contactName;
    @Column(name = "booking_date") public LocalDate bookingDate;
    @Column(name = "start_time") public LocalTime startTime;
    @Column(name = "end_time") public LocalTime endTime;
    public String sport;
    public BigDecimal amount;
    @Enumerated(EnumType.STRING) public Enums.BookingStatus status;
    @Enumerated(EnumType.STRING) public Enums.BookingSource source;
    public String notes;
}
