package com.backend.Sstorage.common.audit;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLogEntry, UUID>, JpaSpecificationExecutor<AuditLogEntry> {
    @Query("select distinct entry.actor from AuditLogEntry entry order by entry.actor")
    List<String> findDistinctActors();

    @Query("select distinct entry.action from AuditLogEntry entry order by entry.action")
    List<String> findDistinctActions();
}
