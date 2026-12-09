package com.backend.Sstorage.common.audit;

import java.time.Instant;
import java.util.UUID;

public record AuditLogResponse(
        UUID id,
        Instant createdAt,
        String action,
        String entityType,
        String entityId,
        String actor,
        String oldValues,
        String newValues
) {
    public static AuditLogResponse from(AuditLogEntry entry) {
        return new AuditLogResponse(entry.getId(), entry.getCreatedAt(), entry.getAction(),
                entry.getEntityType(), entry.getEntityId(), entry.getActor(),
                entry.getOldValues(), entry.getNewValues());
    }
}
