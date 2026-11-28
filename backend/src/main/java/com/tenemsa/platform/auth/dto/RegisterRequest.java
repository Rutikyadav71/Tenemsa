package com.tenemsa.platform.auth.dto;

import com.tenemsa.platform.employee.model.Role;

/**
 * Request body for creating an admin-panel account.
 * The role field only matters for /api/admin/register-by-admin; /api/admin/register ignores it and always creates the bootstrap Owner.
 */
public class RegisterRequest {
    private String name;
    private String email;
    private String password;
    // Only meaningful for /api/admin/register-by-admin (Owner creating an
    // Admin or HR account) — ignored by /api/admin/register, which always
    // creates the bootstrap Owner regardless of what's sent here.
    private Role role;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }
}
