package com.backend.Sstorage.common.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class ApplicationLogAuditAdapter implements AuditPort {
    private static final Logger LOGGER = LoggerFactory.getLogger(ApplicationLogAuditAdapter.class);
    private final AuditLogRepository repository;

    public ApplicationLogAuditAdapter(AuditLogRepository repository) {
        this.repository = repository;
    }

    @Override
    public void record(AuditEvent event) {
        try {
            repository.save(new AuditLogEntry(Instant.now(), event.action(), event.entityType(), event.entityId(),
                    event.actor(), serialize(event.oldValues()), serialize(event.newValues())));
        } catch (RuntimeException exception) {
            LOGGER.error("Could not persist audit event action={} entityType={} actor={}",
                    event.action(), event.entityType(), event.actor(), exception);
            throw exception;
        }
        LOGGER.info("AUDIT action={} entityType={} entityId={} actor={} oldValues={} newValues={}",
                event.action(), event.entityType(), event.entityId(), event.actor(),
                event.oldValues(), event.newValues());
    }

    private String serialize(Object value) {
        return value == null ? null : value.toString();
    }
}
