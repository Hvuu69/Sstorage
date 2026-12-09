package com.backend.Sstorage.common.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "audit_logs", schema = "public")
public class AuditLogEntry {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(nullable = false, length = 100)
    private String action;

    @Column(name = "entity_type", nullable = false, length = 100)
    private String entityType;

    @Column(name = "entity_id", length = 36)
    private String entityId;

    @Column(nullable = false, length = 254)
    private String actor;

    @Column(name = "old_values", columnDefinition = "text")
    private String oldValues;

    @Column(name = "new_values", columnDefinition = "text")
    private String newValues;

    protected AuditLogEntry() {}

    public AuditLogEntry(Instant createdAt, String action, String entityType, UUID entityId,
                         String actor, String oldValues, String newValues) {
        this.createdAt = createdAt;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId == null ? null : entityId.toString();
        this.actor = actor;
        this.oldValues = oldValues;
        this.newValues = newValues;
    }

    public UUID getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public String getAction() { return action; }
    public String getEntityType() { return entityType; }
    public String getEntityId() { return entityId; }
    public String getActor() { return actor; }
    public String getOldValues() { return oldValues; }
    public String getNewValues() { return newValues; }
}
