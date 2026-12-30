package com.turfballers.repository;

import com.turfballers.entity.Attendance;
import org.springframework.data.jpa.repository.*;
import java.time.LocalDate;
import java.util.List;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {
    boolean existsByBookingId(Long bookingId);

    @EntityGraph(attributePaths = {"booking", "booking.member"})
    List<Attendance> findByAttendanceDateBetweenOrderByAttendanceDateDescIdDesc(LocalDate from, LocalDate to);
}
