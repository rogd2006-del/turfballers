package com.turfballers.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** Single row (id = 1). Also used as the lock that serialises booking writes. */
@Entity
@Table(name = "turf_settings")
public class TurfSettings {
    @Id public Long id;
    @Column(name = "turf_name") public String turfName;
    @Column(name = "open_time") public LocalTime openTime;
    @Column(name = "close_time") public LocalTime closeTime;
    @Column(name = "slot_minutes") public int slotMinutes;
    @Column(name = "weekday_rate") public BigDecimal weekdayRate;
    @Column(name = "peak_rate") public BigDecimal peakRate;
    @Column(name = "weekend_rate") public BigDecimal weekendRate;
    @Column(name = "peak_start") public LocalTime peakStart;
    @Column(name = "max_days_ahead") public int maxDaysAhead;
    @Column(name = "updated_at") public LocalDateTime updatedAt;
}
