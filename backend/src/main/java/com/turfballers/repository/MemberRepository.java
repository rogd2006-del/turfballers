package com.turfballers.repository;

import com.turfballers.entity.Enums.MemberStatus;
import com.turfballers.entity.Member;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member, Long> {
    Optional<Member> findByPhone(String phone);
    Optional<Member> findByEmail(String email);
    long countByStatus(MemberStatus status);

    @Query("""
        select m from Member m
        where (:search = '' or lower(m.fullName) like concat('%', :search, '%')
               or lower(coalesce(m.email, '')) like concat('%', :search, '%')
               or m.phone like concat('%', :search, '%'))
          and (:status is null or m.status = :status)
        """)
    Page<Member> search(@Param("search") String search, @Param("status") MemberStatus status, Pageable pageable);
}
