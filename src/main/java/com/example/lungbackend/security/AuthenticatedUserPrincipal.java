package com.example.lungbackend.security;

import java.security.Principal;
import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import com.example.lungbackend.auth.model.UserRole;

public record AuthenticatedUserPrincipal(
        String userId,
        UserRole role
) implements Principal {

    @Override
    public String getName() {
        return userId;
    }

    public Collection<? extends GrantedAuthority> authorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }
}
