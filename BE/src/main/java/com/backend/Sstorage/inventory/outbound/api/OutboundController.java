package com.backend.Sstorage.inventory.outbound.api;

import com.backend.Sstorage.common.web.*;
import com.backend.Sstorage.inventory.outbound.api.dto.*;
import com.backend.Sstorage.inventory.outbound.application.OutboundService;
import com.backend.Sstorage.inventory.outbound.domain.*;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/v1/exports")
public class OutboundController {
    private static final Set<String> SORTS = Set.of("receiptCode", "outboundType", "status", "createdAt", "updatedAt");
    private final OutboundService service;

    public OutboundController(OutboundService service) { this.service = service; }

    @GetMapping
    @PreAuthorize("hasAnyRole('WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public PageResponse<OutboundSummaryResponse> list(
            @RequestParam(required = false) OutboundType type,
            @RequestParam(required = false) OutboundStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort) {
        return PageResponse.from(service.list(type, status, PageRequestFactory.create(page, size, sort, SORTS)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public OutboundDetailResponse get(@PathVariable UUID id) { return service.get(id); }

    @PostMapping("/dealer")
    @PreAuthorize("hasRole('WAREHOUSE_STAFF')")
    public ResponseEntity<OutboundDetailResponse> createDealer(@Valid @RequestBody CreateDealerOutboundRequest input) {
        OutboundDetailResponse response = service.createDealer(input);
        return ResponseEntity.created(URI.create("/api/v1/exports/" + response.outbound().id())).body(response);
    }

    @PostMapping("/disposals")
    @PreAuthorize("hasRole('WAREHOUSE_STAFF')")
    public ResponseEntity<OutboundDetailResponse> createDisposal(@Valid @RequestBody CreateDisposalOutboundRequest input) {
        OutboundDetailResponse response = service.createDisposal(input);
        return ResponseEntity.created(URI.create("/api/v1/exports/" + response.outbound().id())).body(response);
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('WAREHOUSE_STAFF')")
    public OutboundDetailResponse submit(@PathVariable UUID id) { return service.submit(id); }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('WAREHOUSE_MANAGER')")
    public OutboundDetailResponse approve(@PathVariable UUID id) { return service.approve(id); }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('WAREHOUSE_MANAGER')")
    public OutboundDetailResponse reject(@PathVariable UUID id, @Valid @RequestBody ReviewOutboundRequest input) {
        return service.reject(id, input);
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasRole('WAREHOUSE_STAFF')")
    public OutboundDetailResponse confirm(@PathVariable UUID id) { return service.confirm(id); }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasRole('WAREHOUSE_STAFF')")
    public OutboundDetailResponse cancel(@PathVariable UUID id) { return service.cancel(id); }

    @GetMapping("/{id}/evidences")
    @PreAuthorize("hasAnyRole('WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public List<OutboundEvidenceResponse> evidences(@PathVariable UUID id) { return service.evidences(id); }

    @PostMapping(value = "/{id}/evidences", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('WAREHOUSE_STAFF')")
    public ResponseEntity<OutboundEvidenceResponse> addEvidence(
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            @RequestParam EvidenceType evidenceType,
            @RequestParam(required = false) String note,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime capturedAt) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.addEvidence(id, evidenceType, note, capturedAt, file));
    }

    @GetMapping("/{id}/evidences/{evidenceId}/content")
    @PreAuthorize("hasAnyRole('WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<?> evidenceContent(@PathVariable UUID id, @PathVariable UUID evidenceId) {
        var download = service.evidenceContent(id, evidenceId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(download.filename()).build().toString())
                .body(download.resource());
    }

    @DeleteMapping("/{id}/evidences/{evidenceId}")
    @PreAuthorize("hasRole('WAREHOUSE_STAFF')")
    public ResponseEntity<Void> deleteEvidence(@PathVariable UUID id, @PathVariable UUID evidenceId) {
        service.deleteEvidence(id, evidenceId);
        return ResponseEntity.noContent().build();
    }
}
