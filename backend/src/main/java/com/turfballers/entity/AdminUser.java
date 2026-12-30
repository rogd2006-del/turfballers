package com.turfballers.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "admin_users")
public class AdminUser extends Base {
    public String email;
    @Column(name = "password_hash") public String passwordHash;
    @Column(name = "full_name") public String fullName;
    /** Bumped on logout and password change, which invalidates issued tokens. */
    @Column(name = "token_version") public int tokenVersion;
    @Column(name = "last_login_at") public LocalDateTime lastLoginAt;
}
