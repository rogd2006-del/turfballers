package com.turfballers.service;

import com.turfballers.entity.ActivityLog;
import com.turfballers.exception.ApiException;
import com.turfballers.repository.ActivityLogRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/** Audit log and small input helpers shared by the services. */
@Component
public class Support {
    private final ActivityLogRepository logs;

    Support(ActivityLogRepository logs) {
        this.logs = logs;
    }

    public void log(String action, String type, Long id, String details) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        ActivityLog entry = new ActivityLog();
        entry.actor = auth == null || "anonymousUser".equals(auth.getName()) ? "public" : auth.getName();
        entry.action = action;
        entry.entityType = type;
        entry.entityId = id;
        entry.details = details != null && details.length() > 1000 ? details.substring(0, 1000) : details;
        logs.save(entry);
    }

    /** Digits only; an Indian +91 or leading 0 is dropped so the same person matches. */
    public static String phone(String raw) {
        String digits = raw == null ? "" : raw.replaceAll("[\\s()+.-]", "");
        if (digits.matches("91\\d{10}")) digits = digits.substring(2);
        else if (digits.matches("0\\d{10}")) digits = digits.substring(1);
        if (!digits.matches("\\d{10,15}")) throw ApiException.badRequest("Enter a valid mobile number (10 to 15 digits)");
        return digits;
    }

    public static String email(String raw) {
        return blank(raw) == null ? null : raw.trim().toLowerCase(Locale.ROOT);
    }

    public static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    public static String term(String search) {
        return search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
    }

    public static PageRequest page(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 200), sort);
    }
}
