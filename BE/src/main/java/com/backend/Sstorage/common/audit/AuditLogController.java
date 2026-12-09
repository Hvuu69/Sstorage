package com.backend.Sstorage.common.audit;

import com.backend.Sstorage.common.web.PageRequestFactory;
import com.backend.Sstorage.common.web.PageResponse;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/admin/audit")
@PreAuthorize("hasRole('ADMIN')")
public class AuditLogController {

    private static final Set<String> ALLOWED_SORTS =
            Set.of("createdAt", "actor", "action");

    private final AuditLogService service;

    public AuditLogController(AuditLogService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<AuditLogResponse> list(
            @RequestParam(required = false)
            String actor,

            @RequestParam(required = false)
            String action,

            @RequestParam(required = false)
            @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE_TIME
            )
            Instant from,

            @RequestParam(required = false)
            @DateTimeFormat(
                    iso = DateTimeFormat.ISO.DATE_TIME
            )
            Instant to,

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "20")
            int size,

            @RequestParam(defaultValue = "createdAt,desc")
            String sort
    ) {

        return PageResponse.from(
                service.list(
                        actor,
                        action,
                        from,
                        to,
                        PageRequestFactory.create(
                                page,
                                size,
                                sort,
                                ALLOWED_SORTS
                        )
                )
        );
    }

    @GetMapping("/filters")
    public AuditFilterOptions filters() {
        return service.filters();
    }
}