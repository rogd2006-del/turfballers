package com.turfballers.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** Registration request DTO */
@Data
public class RegisterRequest {
    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    @jakarta.validation.constraints.Pattern(regexp = "[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+", message = "Invalid email format")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 6, message = "Password must be at least 6 characters")
    private String password;

    // Names are shown on admin pages, so markup characters are rejected
    @jakarta.validation.constraints.Pattern(regexp = "[^<>\"`&\\\\]*", message = "Name contains characters that are not allowed")
    private String fullName;
}
