package com.turfballers.service;

import com.turfballers.dto.Requests;
import com.turfballers.dto.Responses.*;
import com.turfballers.entity.AdminUser;
import com.turfballers.exception.ApiException;
import com.turfballers.repository.AdminUserRepository;
import com.turfballers.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@Transactional
public class AuthService {
    private final AdminUserRepository admins;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final Support support;
    /** Compared against when the email is unknown, so both cases take the same time. */
    private final String dummyHash;

    AuthService(AdminUserRepository admins, PasswordEncoder encoder, JwtService jwt, Support support) {
        this.admins = admins;
        this.encoder = encoder;
        this.jwt = jwt;
        this.support = support;
        this.dummyHash = encoder.encode("no-such-account");
    }

    public Session login(Requests.Login request) {
        AdminUser admin = admins.findByEmail(Support.email(request.email())).orElse(null);
        if (!encoder.matches(request.password(), admin == null ? dummyHash : admin.passwordHash) || admin == null) {
            throw ApiException.unauthorized("Invalid email or password");
        }
        admin.lastLoginAt = LocalDateTime.now();
        support.log("LOGIN", "ADMIN", admin.id, admin.email);
        return new Session(jwt.issue(admin), new Me(admin.email, admin.fullName));
    }

    @Transactional(readOnly = true)
    public Me me(String email) {
        AdminUser admin = require(email);
        return new Me(admin.email, admin.fullName);
    }

    /** Invalidates every token issued so far. */
    public void logout(String email) {
        AdminUser admin = require(email);
        admin.tokenVersion++;
        support.log("LOGOUT", "ADMIN", admin.id, null);
    }

    public void changePassword(String email, Requests.ChangePassword request) {
        AdminUser admin = require(email);
        if (!encoder.matches(request.currentPassword(), admin.passwordHash)) {
            throw ApiException.badRequest("Current password is incorrect");
        }
        // BCrypt reads at most 72 bytes, which is fewer than 72 characters for some alphabets
        if (request.newPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("New password is too long");
        }
        admin.passwordHash = encoder.encode(request.newPassword());
        admin.tokenVersion++;
        support.log("PASSWORD_CHANGE", "ADMIN", admin.id, null);
    }

    private AdminUser require(String email) {
        return admins.findByEmail(email).orElseThrow(() -> ApiException.unauthorized("Please sign in"));
    }
}
