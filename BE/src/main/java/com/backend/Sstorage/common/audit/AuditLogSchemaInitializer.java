package com.backend.Sstorage.common.audit;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AuditLogSchemaInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbcTemplate;

    public AuditLogSchemaInitializer(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.execute("ALTER TABLE public.audit_logs ADD COLUMN IF NOT EXISTS actor VARCHAR(254) NOT NULL DEFAULT 'system'");
    }
}
