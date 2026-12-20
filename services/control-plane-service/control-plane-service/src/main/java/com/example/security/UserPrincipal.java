package com.example.security;

import com.example.entity.User;
import com.example.entity.UserRole;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Getter
public class UserPrincipal implements UserDetails {

    private final UUID userId;
    private final UUID workspaceId;
    private final String email;
    private final String password;
    private final UserRole role;

    public UserPrincipal(UUID userId, UUID workspaceId, String email, String password, UserRole role) {
        this.userId = userId;
        this.workspaceId = workspaceId;
        this.email = email;
        this.password = password;
        this.role = role;
    }

    public static UserPrincipal from(User user){
        return new UserPrincipal(
                user.getId(),
                user.getWorkspace().getId(),
                user.getEmail(),
                user.getPasswordHash(),
                user.getRole()
        );
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getUsername() {
        return email;
    }
}
