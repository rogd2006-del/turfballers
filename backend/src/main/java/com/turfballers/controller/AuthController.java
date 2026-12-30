package com.turfballers.controller;

import com.turfballers.dto.Requests;
import com.turfballers.dto.Responses.*;
import com.turfballers.security.RateLimiter;
import com.turfballers.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService auth;
    private final RateLimiter limiter;
    private final int loginLimit;

    AuthController(AuthService auth, RateLimiter limiter, @Value("${app.rate-limit.login}") int loginLimit) {
        this.auth = auth;
        this.limiter = limiter;
        this.loginLimit = loginLimit;
    }

    @PostMapping("/login")
    Session login(@Valid @RequestBody Requests.Login body, HttpServletRequest request) {
        limiter.check("login", request.getRemoteAddr(), loginLimit);
        return auth.login(body);
    }

    @GetMapping("/me")
    Me me(Principal principal) {
        return auth.me(principal.getName());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(Principal principal) {
        auth.logout(principal.getName());
    }

    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(Principal principal, @Valid @RequestBody Requests.ChangePassword body) {
        auth.changePassword(principal.getName(), body);
    }
}
