
package com.backend.Sstorage.security.auth;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.*;
import com.backend.Sstorage.security.user.AppUser;
import jakarta.validation.Valid;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final PasswordChangeService passwordChangeService;

    public AuthController(AuthService authService, PasswordChangeService passwordChangeService) {
        this.authService = authService;
        this.passwordChangeService = passwordChangeService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @RequestBody LoginRequest request) {

        if (request.email() == null
                || request.email().isBlank()
                || request.password() == null
                || request.password().isBlank()) {

            return ResponseEntity.badRequest().body(
                Map.of(
                    "message",
                    "Vui lòng nhập email và mật khẩu"
                )
            );
        }

        try {
            return ResponseEntity.ok(
                authService.login(request)
            );
        } catch (AuthenticationException ex) {
            return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(Map.of(
                    "message",
                    "Tên đăng nhập hoặc mật khẩu không đúng"
                ));
        }
    }

    @GetMapping("/me")
    public AuthUserResponse currentUser(Authentication authentication) {
        return AuthUserResponse.from((AppUser) authentication.getPrincipal());
    }

    @PostMapping("/change-initial-password")
    public AuthUserResponse changeInitialPassword(
            Authentication authentication,
            @Valid @RequestBody ChangeInitialPasswordRequest request) {
        return passwordChangeService.changeInitialPassword(authentication.getName(), request);
    }
}
