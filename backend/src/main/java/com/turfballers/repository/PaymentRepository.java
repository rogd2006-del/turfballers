package com.turfballers.repository;

import com.turfballers.entity.Enums.PaymentMethod;
import com.turfballers.entity.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.*;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    @EntityGraph(attributePaths = {"booking", "booking.member"})
    List<Payment> findByBookingIdOrderByPaidOnAscIdAsc(Long bookingId);

    List<Payment> findByBookingIdIn(Collection<Long> bookingIds);

    @EntityGraph(attributePaths = {"booking", "booking.member"})
    List<Payment> findByBookingMemberIdOrderByPaidOnDescIdDesc(Long memberId);

    @EntityGraph(attributePaths = {"booking", "booking.member"})
    List<Payment> findByPaidOnBetweenOrderByPaidOnAscIdAsc(LocalDate from, LocalDate to);

    @EntityGraph(attributePaths = {"booking", "booking.member"})
    @Query("""
        select p from Payment p
        where (:search = '' or lower(p.booking.reference) like concat('%', :search, '%')
               or lower(p.booking.member.fullName) like concat('%', :search, '%')
               or lower(coalesce(p.referenceNumber, '')) like concat('%', :search, '%'))
          and (:method is null or p.method = :method)
        """)
    Page<Payment> search(@Param("search") String search, @Param("method") PaymentMethod method, Pageable pageable);
}
