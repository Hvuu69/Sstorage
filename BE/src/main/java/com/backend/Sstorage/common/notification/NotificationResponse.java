package com.backend.Sstorage.common.notification;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        String title,
        String message,
        String type,
        String entityType,
        UUID entityId,
        String actor,
        Instant createdAt,
        boolean read
) {
}