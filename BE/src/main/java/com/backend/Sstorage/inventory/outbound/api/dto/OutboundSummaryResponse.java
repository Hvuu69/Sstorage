package com.backend.Sstorage.inventory.outbound.api.dto;

import com.backend.Sstorage.inventory.outbound.domain.*;
import java.time.OffsetDateTime;
import java.util.UUID;

public record OutboundSummaryResponse(UUID id, String receiptCode, OutboundType outboundType,
        OutboundStatus status, DisposalReason disposalReason, UUID requestId, String requestCode,
        UUID dealerId, String dealerName, long totalQuantity, int itemCount, UUID createdBy,
        UUID reviewedBy, UUID confirmedBy, OffsetDateTime reviewedAt, OffsetDateTime confirmedAt,
        OffsetDateTime createdAt, OffsetDateTime updatedAt) {
    public static OutboundSummaryResponse from(OutboundReceipt receipt) {
        var request = receipt.getRequest();
        return new OutboundSummaryResponse(receipt.getId(), receipt.getReceiptCode(), receipt.getOutboundType(),
                receipt.getStatus(), receipt.getDisposalReason(), request == null ? null : request.getId(),
                request == null ? null : request.getRequestCode(),
                request == null ? null : request.getDealer().getId(),
                request == null ? null : request.getDealer().getName(),
                receipt.getItems().stream().mapToLong(OutboundItem::getQuantity).sum(), receipt.getItems().size(),
                receipt.getCreatedBy().getId(), receipt.getReviewedBy() == null ? null : receipt.getReviewedBy().getId(),
                receipt.getConfirmedBy() == null ? null : receipt.getConfirmedBy().getId(), receipt.getReviewedAt(),
                receipt.getConfirmedAt(), receipt.getCreatedAt(), receipt.getUpdatedAt());
    }
}
