
package com.backend.Sstorage.common.audit;

import com.backend.Sstorage.common.notification.WarehouseNotificationPublisher;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class ApplicationLogAuditAdapter implements AuditPort {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(ApplicationLogAuditAdapter.class);

    private final AuditLogRepository repository;

    private final WarehouseNotificationPublisher notificationPublisher;

    public ApplicationLogAuditAdapter(
            AuditLogRepository repository,
            WarehouseNotificationPublisher notificationPublisher
    ) {
        this.repository = repository;
        this.notificationPublisher = notificationPublisher;
    }

    @Override
    public void record(AuditEvent event) {

        try {

            // 1. Ghi nhật ký hệ thống như trước.
            AuditLogEntry saved = repository.save(
                    new AuditLogEntry(
                            Instant.now(),
                            event.action(),
                            event.entityType(),
                            event.entityId(),
                            event.actor(),
                            serialize(event.oldValues()),
                            serialize(event.newValues())
                    )
            );

            // 2. Phát thông báo nghiệp vụ riêng.
            notificationPublisher.publish(
                    event,
                    saved.getId()
            );

            LOGGER.info(
                    "AUDIT action={} entityType={} entityId={} actor={}",
                    event.action(),
                    event.entityType(),
                    event.entityId(),
                    event.actor()
            );

        } catch (RuntimeException exception) {

            LOGGER.error(
                    "Could not process audit event action={} entityType={} actor={}",
                    event.action(),
                    event.entityType(),
                    event.actor(),
                    exception
            );

            throw exception;
        }
    }

    private String serialize(Object value) {
        return value == null ? null : value.toString();
    }
}
