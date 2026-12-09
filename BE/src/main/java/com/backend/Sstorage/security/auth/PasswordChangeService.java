package com.backend.Sstorage.security.auth;

import com.backend.Sstorage.common.error.InvalidRequestException;
import com.backend.Sstorage.common.error.ResourceNotFoundException;
import com.backend.Sstorage.common.audit.AuditEvent;
import com.backend.Sstorage.common.audit.AuditPort;
import com.backend.Sstorage.security.user.AppUser;
import com.backend.Sstorage.security.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PasswordChangeService {
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuditPort auditPort;

    public PasswordChangeService(UserRepository users, PasswordEncoder passwordEncoder, AuditPort auditPort) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.auditPort = auditPort;
    }

    @Transactional
    public AuthUserResponse changeInitialPassword(String email, ChangeInitialPasswordRequest request) {
        AppUser user = users.findByEmailIgnoreCase(email).orElseThrow(() ->
                new ResourceNotFoundException("USER_NOT_FOUND", "Không tìm thấy tài khoản."));
        if (!user.isMustChangePassword()) {
            throw new InvalidRequestException("PASSWORD_CHANGE_NOT_REQUIRED", "Tài khoản không cần đổi mật khẩu khởi tạo.");
        }
        if (!request.password().equals(request.confirmPassword())) {
            throw new InvalidRequestException("PASSWORD_CONFIRMATION_MISMATCH", "Mật khẩu xác nhận không khớp.");
        }
        if (passwordEncoder.matches(request.password(), user.getPassword())) {
            throw new InvalidRequestException("PASSWORD_MUST_BE_NEW", "Vui lòng chọn mật khẩu khác mật khẩu tạm thời.");
        }
        user.changePassword(passwordEncoder.encode(request.password()));
        auditPort.record(new AuditEvent("USER_INITIAL_PASSWORD_CHANGED", "USER_ACCOUNT", user.getId(),
                user.getUsername(), null, null));
        return AuthUserResponse.from(user);
    }
}
