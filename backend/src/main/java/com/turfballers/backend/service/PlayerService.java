package com.turfballers.backend.service;

import com.turfballers.backend.dto.BookingRequestDto;
import com.turfballers.backend.dto.BookingResponseDto;
import com.turfballers.backend.dto.PaymentResponseDto;
import com.turfballers.backend.exception.ResourceNotFoundException;
import com.turfballers.backend.model.Booking;
import com.turfballers.backend.model.Member;
import com.turfballers.backend.model.User;
import com.turfballers.backend.repository.BookingRepository;
import com.turfballers.backend.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Limits a player account to its own records. */
@Service
@RequiredArgsConstructor
public class PlayerService {

    private final BookingRepository bookingRepository;
    private final MemberRepository memberRepository;
    private final BookingService bookingService;
    private final PaymentService paymentService;

    public static boolean isPlayer(User user) {
        return !"ADMIN".equals(user.getRole());
    }

    public Page<BookingResponseDto> bookings(User user, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by("bookingDate").descending());
        return bookingRepository.findByMemberId(memberId(user), pageable).map(BookingResponseDto::from);
    }

    /** The timetable shows other people's slots as taken, without saying who holds them. */
    public List<BookingResponseDto> calendar(User user, LocalDate start, LocalDate end) {
        Long own = memberId(user);
        return bookingService.getBookingsByDateRange(start, end).stream()
            .map(b -> own.equals(b.getMemberId()) ? b : BookingResponseDto.builder()
                .memberName("Booked")
                .turfName(b.getTurfName())
                .bookingDate(b.getBookingDate())
                .startTime(b.getStartTime())
                .endTime(b.getEndTime())
                .status(b.getStatus())
                .build())
            .toList();
    }

    public BookingResponseDto booking(User user, Long id) {
        ownBooking(user, id);
        return bookingService.getBookingById(id);
    }

    public BookingResponseDto book(User user, BookingRequestDto dto) {
        if (dto.getBookingDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Booking date cannot be in the past");
        }
        if (!dto.getEndTime().isAfter(dto.getStartTime())) {
            throw new IllegalArgumentException("End time must be after start time");
        }
        if (dto.getTurfName().matches(".*[<>].*")) {
            throw new IllegalArgumentException("Invalid sport or format");
        }
        dto.setMemberId(memberId(user));
        dto.setStatus(Booking.BookingStatus.CONFIRMED);
        dto.setAmount(price(dto.getBookingDate(), dto.getStartTime(), dto.getEndTime()));
        return bookingService.createBooking(dto);
    }

    public BookingResponseDto cancel(User user, Long id) {
        if (ownBooking(user, id).getBookingDate().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Past bookings cannot be cancelled");
        }
        return bookingService.cancelBooking(id);
    }

    public List<PaymentResponseDto> payments(User user) {
        return paymentService.getPaymentsByMember(memberId(user));
    }

    /** Same hourly rates as the booking form; players cannot set their own price. */
    private static BigDecimal price(LocalDate date, LocalTime start, LocalTime end) {
        boolean weekend = date.getDayOfWeek() == DayOfWeek.SATURDAY || date.getDayOfWeek() == DayOfWeek.SUNDAY;
        int rate = weekend ? 1400 : (start.getHour() >= 17 || end.getHour() > 17) ? 1200 : 800;
        double hours = Math.max(0.5, Duration.between(start, end).toMinutes() / 60.0);
        return BigDecimal.valueOf(Math.round(hours * rate));
    }

    private Long memberId(User user) {
        return memberRepository.findByEmail(user.getEmail())
            .map(Member::getId)
            .orElseThrow(() -> new ResourceNotFoundException("No member profile for this account"));
    }

    /** Someone else's booking is reported as not found. */
    private Booking ownBooking(User user, Long id) {
        Long own = memberId(user);
        return bookingRepository.findById(id)
            .filter(b -> b.getMember().getId().equals(own))
            .orElseThrow(() -> new ResourceNotFoundException("Booking", id));
    }
}