package com.turfballers.service;

import com.turfballers.dto.Requests;
import com.turfballers.dto.Responses.*;
import com.turfballers.entity.Enums.*;
import com.turfballers.entity.Member;
import com.turfballers.exception.ApiException;
import com.turfballers.repository.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
public class MemberService {
    private final MemberRepository members;
    private final BookingRepository bookings;
    private final PaymentRepository payments;
    private final Ledger ledger;
    private final Support support;
    private final Clock clock;

    MemberService(MemberRepository members, BookingRepository bookings, PaymentRepository payments,
                  Ledger ledger, Support support, Clock clock) {
        this.members = members;
        this.bookings = bookings;
        this.payments = payments;
        this.ledger = ledger;
        this.support = support;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<MemberView> search(String search, MemberStatus status, int page, int size) {
        Page<Member> result = members.search(Support.term(search), status,
                Support.page(page, size, Sort.by("fullName").and(Sort.by("id"))));
        return new PageResult<>(result.map(MemberView::of).getContent(), result.getNumber(),
                result.getTotalPages(), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public MemberDetail detail(Long id) {
        Member member = require(id);
        var history = ledger.views(bookings.findByMemberIdOrderByBookingDateDescStartTimeDesc(id));
        var paid = payments.findByBookingMemberIdOrderByPaidOnDescIdDesc(id);
        BigDecimal outstanding = history.stream().map(BookingView::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new MemberDetail(MemberView.of(member), history, paid.stream().map(PaymentView::of).toList(),
                Ledger.total(paid).net(), outstanding);
    }

    public MemberView create(Requests.MemberForm form) {
        Member member = new Member();
        member.registeredOn = LocalDate.now(clock);
        apply(member, form);
        members.save(member);
        support.log("CREATE", "MEMBER", member.id, member.fullName);
        return MemberView.of(member);
    }

    public MemberView update(Long id, Requests.MemberForm form) {
        Member member = require(id);
        apply(member, form);
        support.log("UPDATE", "MEMBER", id, member.fullName + " (" + member.status + ")");
        return MemberView.of(member);
    }

    /** Members are never deleted: their bookings and payments must stay. */
    public void deactivate(Long id) {
        Member member = require(id);
        member.status = MemberStatus.INACTIVE;
        support.log("DEACTIVATE", "MEMBER", id, member.fullName);
    }

    Member require(Long id) {
        return members.findById(id).orElseThrow(() -> ApiException.notFound("Member not found"));
    }

    private void apply(Member member, Requests.MemberForm form) {
        String phone = Support.phone(form.phone());
        String email = Support.email(form.email());
        members.findByPhone(phone).filter(other -> !other.id.equals(member.id)).ifPresent(other -> {
            throw ApiException.conflict("A member with this mobile number already exists: " + other.fullName);
        });
        if (email != null) {
            members.findByEmail(email).filter(other -> !other.id.equals(member.id)).ifPresent(other -> {
                throw ApiException.conflict("A member with this email already exists: " + other.fullName);
            });
        }
        member.fullName = form.fullName().trim();
        member.phone = phone;
        member.email = email;
        member.notes = Support.blank(form.notes());
        if (form.membershipPlan() != null) member.membershipPlan = form.membershipPlan();
        if (form.status() != null) member.status = form.status();
    }
}
