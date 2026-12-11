package com.example.demo.identity.domain;

import com.example.demo.identity.api.UserRole;
import jakarta.persistence.*;

@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    @Column(length = 50)
    private String username;

    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50, columnDefinition = "varchar(50)")
    private UserRole role;

    @Column(nullable = false, length = 50)
    private String organizationId;

    @Column(nullable = false)
    private boolean enabled = true;

    protected UserEntity() {
    }

    public UserEntity(String username, String password, UserRole role, String organizationId) {
        this.username = (username != null) ? username.toLowerCase().trim() : null;
        this.password = password;
        this.role = role;
        this.organizationId = organizationId;
        this.enabled = true;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public UserRole getRole() {
        return role;
    }

    public String getOrganizationId() {
        return organizationId;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
