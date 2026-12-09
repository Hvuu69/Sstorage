package com.backend.Sstorage.security.auth;

import com.backend.Sstorage.security.jwt.JwtService;
import com.backend.Sstorage.security.user.AppUser;
import com.backend.Sstorage.common.audit.AuditEvent;
import com.backend.Sstorage.common.audit.AuditPort;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;

import java.util.stream.Collectors;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final AuditPort auditPort;

    public AuthService(
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            AuditPort auditPort) {

        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.auditPort = auditPort;
    }

    public LoginResponse login(LoginRequest request) {

        Authentication authentication =
                authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                request.email().trim(),
                                request.password()
                        )
                );

        AppUser user = (AppUser) authentication.getPrincipal();
        auditPort.record(new AuditEvent("USER_LOGIN", "USER_ACCOUNT", user.getId(),
                user.getUsername(), null, null));

        String token = jwtService.generateToken(user);

        var roles = user.getAuthorities()
                .stream()
                .map(authority ->
                        authority.getAuthority()
                                .replaceFirst("^ROLE_", "")
                )
                .collect(Collectors.toSet());

        return new LoginResponse(
                token,
                "Bearer",
                jwtService.getExpirationSeconds(),
                user.getUsername(),
                roles,
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getRole().getCode().name(),
                user.getDealerId(),
                user.isMustChangePassword()
        );
    }
}
