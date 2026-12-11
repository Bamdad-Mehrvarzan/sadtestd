package com.example.demo.common.security;

import com.example.demo.identity.api.UserRole;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

public class PicusUserDetails implements UserDetails {

    private final String username;
    private final String password;
    private final UserRole role;
    private final String organizationId;

    public PicusUserDetails(String username, String password, UserRole role, String organizationId) {
        this.username = username;
        this.password = password;
        this.role = role;
        this.organizationId = organizationId;
    }

    public UserRole getRole() {
        return role;
    }

    public String getOrganizationId() {
        return organizationId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return password;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
