package com.example.service;

import com.example.dto.AuthResponse;
import com.example.dto.LoginRequest;
import com.example.dto.RegisterRequest;
import com.example.entity.User;
import com.example.entity.UserRole;
import com.example.entity.Workspace;
import com.example.repository.UserRepository;
import com.example.repository.WorkspaceRepository;
import com.example.security.JwtService;
import com.example.security.UserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserRepository userRepository;
    private final WorkspaceRepository workspaceRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    @Transactional
    public AuthResponse register(RegisterRequest req){
        String normalizedEmail = req.email().trim().toLowerCase();
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new IllegalArgumentException("Email is already registered");
        }

        // Public status page URL එකට clean slug එකක් හදනවා (උදා: "my-shop-a1b2")
        String baseSlug = req.workspaceName().toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");
        String uniqueSlug = baseSlug + "-" + UUID.randomUUID().toString().substring(0, 6);

        Workspace workspace = workspaceRepository.save(Workspace.builder()
                .name(req.workspaceName().trim())
                .slug(uniqueSlug)
                .build());

        User user = userRepository.save(User.builder()
                .workspace(workspace)
                .fullName(req.fullName().trim())
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(req.password()))
                .role(UserRole.OWNER)
                .build());

        UserPrincipal principal = UserPrincipal.from(user);
        String token = jwtService.generateToken(principal);

        return new AuthResponse(token, "Bearer", user.getId(), workspace.getId(), workspace.getSlug(), user.getEmail());

    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(req.email().trim().toLowerCase(), req.password())
        );

        UserPrincipal principal = (UserPrincipal) auth.getPrincipal();
        String token = jwtService.generateToken(principal);

        Workspace workspace = workspaceRepository.findById(principal.getWorkspaceId())
                .orElseThrow();

        return new AuthResponse(
                token, "Bearer",
                principal.getUserId(), principal.getWorkspaceId(),
                workspace.getSlug(), principal.getEmail()
        );
    }
}
