package com.turfballers.entity;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "attendance")
public class Attendance extends Base {
    @OneToOne(optional = false) @JoinColumn(name = "booking_id") public Booking booking;
    @Column(name = "attendance_date") public LocalDate attendanceDate;
    @Enumerated(EnumType.STRING) public Enums.AttendanceStatus status;
    public String notes;
}
