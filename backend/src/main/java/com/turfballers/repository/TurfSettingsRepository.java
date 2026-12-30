package com.turfballers.repository;

import com.turfballers.entity.TurfSettings;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;

public interface TurfSettingsRepository extends JpaRepository<TurfSettings, Long> {
    /** SELECT ... FOR UPDATE: only one booking can be written at a time (there is one turf). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from TurfSettings s where s.id = 1")
    TurfSettings lock();
}
