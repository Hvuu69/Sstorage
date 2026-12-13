package com.backend.Sstorage.inventory.outbound.api.dto;

import com.backend.Sstorage.inventory.outbound.domain.EvidenceType;
import com.backend.Sstorage.inventory.outbound.domain.OutboundEvidence;
import java.time.OffsetDateTime;
import java.util.UUID;

public record OutboundEvidenceResponse(UUID id, EvidenceType evidenceType, String originalFilename,
                                       String contentType, long fileSize, String note, UUID uploadedBy,
                                       OffsetDateTime capturedAt, OffsetDateTime uploadedAt,
                                       String contentUrl) {
    public static OutboundEvidenceResponse from(OutboundEvidence evidence) {
        return new OutboundEvidenceResponse(evidence.getId(), evidence.getEvidenceType(),
                evidence.getOriginalFilename(), evidence.getContentType(), evidence.getFileSize(),
                evidence.getNote(), evidence.getUploadedBy().getId(), evidence.getCapturedAt(),
                evidence.getUploadedAt(), "/api/v1/exports/" + evidence.getOutbound().getId()
                        + "/evidences/" + evidence.getId() + "/content");
    }
}
