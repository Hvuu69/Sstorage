package com.backend.Sstorage.common.audit;

import com.backend.Sstorage.common.error.InvalidRequestException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class AuditLogService {
    private final AuditLogRepository repository;

    public AuditLogService(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> list(String actor, String action, Instant from, Instant to, Pageable pageable) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new InvalidRequestException("INVALID_AUDIT_TIME_RANGE", "Thời gian bắt đầu phải trước thời gian kết thúc.");
        }
        Specification<AuditLogEntry> specification = (root, query, builder) -> builder.conjunction();
        if (actor != null && !actor.isBlank()) {
            specification = specification.and((root, query, builder) -> builder.equal(root.get("actor"), actor));
        }
        if (action != null && !action.isBlank()) {
            specification = specification.and((root, query, builder) -> builder.equal(root.get("action"), action));
        }
        if (from != null) {
            specification = specification.and((root, query, builder) -> builder.greaterThanOrEqualTo(root.get("createdAt"), from));
        }
        if (to != null) {
            specification = specification.and((root, query, builder) -> builder.lessThanOrEqualTo(root.get("createdAt"), to));
        }
        return repository.findAll(specification, pageable).map(AuditLogResponse::from);
    }

    @Transactional(readOnly = true)
    public AuditFilterOptions filters() {
        return new AuditFilterOptions(repository.findDistinctActors(), repository.findDistinctActions());
    }
}
