package com.citypick.security;

import java.util.Date;

public class LoginUser {
    private final Long id;
    private final String username;
    private final String role;
    private final String jti;
    private final Date expiresAt;

    public LoginUser(Long id, String username, String role, String jti, Date expiresAt) {
        this.id = id;
        this.username = username;
        this.role = role;
        this.jti = jti;
        this.expiresAt = expiresAt;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getRole() { return role; }
    public String getJti() { return jti; }
    public Date getExpiresAt() { return expiresAt; }

    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }
}
