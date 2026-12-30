package com.turfballers.repository;

import com.turfballers.entity.Booking;
import com.turfballers.entity.Enums.BookingStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    boolean existsByReference(String reference);

    @EntityGraph(attributePaths = "member")
    Optional<Booking> findByReference(String reference);

    /** Bookings holding the turf (confirmed or played) that intersect the given time. */
    @Query("""
        select count(b) from Booking b
        where b.bookingDate = :date
          and b.status in (com.turfballers.entity.Enums.BookingStatus.CONFIRMED,
                           com.turfballers.entity.Enums.BookingStatus.COMPLETED)
          and b.startTime < :end and b.endTime > :start
          and (:excludeId is null or b.id <> :excludeId)
        """)
    long countClashes(@Param("date") LocalDate date, @Param("start") LocalTime start,
                      @Param("end") LocalTime end, @Param("excludeId") Long excludeId);

    @EntityGraph(attributePaths = "member")
    @Query("""
        select b from Booking b
        where (:search = '' or lower(b.reference) like concat('%', :search, '%')
               or lower(b.contactName) like concat('%', :search, '%')
               or lower(b.member.fullName) like concat('%', :search, '%')
               or b.member.phone like concat('%', :search, '%'))
          and (:status is null or b.status = :status)
          and b.bookingDate >= :from and b.bookingDate <= :to
        """)
    Page<Booking> search(@Param("search") String search, @Param("status") BookingStatus status,
                         @Param("from") LocalDate from, @Param("to") LocalDate to, Pageable pageable);

    @EntityGraph(attributePaths = "member")
    List<Booking> findByBookingDateBetweenOrderByBookingDateAscStartTimeAsc(LocalDate from, LocalDate to);

    @EntityGraph(attributePaths = "member")
    List<Booking> findByMemberIdOrderByBookingDateDescStartTimeDesc(Long memberId);

    @EntityGraph(attributePaths = "member")
    List<Booking> findTop6ByOrderByCreatedAtDesc();

    long countByStatus(BookingStatus status);

    long countByBookingDateAndStatusIn(LocalDate date, Collection<BookingStatus> statuses);

    @Query("""
        select count(b) from Booking b
        where b.status = com.turfballers.entity.Enums.BookingStatus.CONFIRMED
          and (b.bookingDate > :today or (b.bookingDate = :today and b.endTime > :now))
        """)
    long countUpcoming(@Param("today") LocalDate today, @Param("now") LocalTime now);

    @Query("""
        select count(b) from Booking b
        where b.member.phone = :phone and b.status = com.turfballers.entity.Enums.BookingStatus.PENDING
          and b.bookingDate >= :today
        """)
    long countOpenRequests(@Param("phone") String phone, @Param("today") LocalDate today);

    @Query("""
        select count(b) from Booking b
        where b.member.phone = :phone and b.bookingDate = :date and b.startTime = :start
          and b.status in (com.turfballers.entity.Enums.BookingStatus.PENDING,
                           com.turfballers.entity.Enums.BookingStatus.CONFIRMED)
        """)
    long countSameRequest(@Param("phone") String phone, @Param("date") LocalDate date, @Param("start") LocalTime start);
}
