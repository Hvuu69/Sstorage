package com.backend.Sstorage.inventory.outbound.api.dto;

import com.backend.Sstorage.inventory.outbound.domain.OutboundReceipt;
import java.util.List;

public record OutboundDetailResponse(OutboundSummaryResponse outbound, String note, String reviewNote,
        List<OutboundItemResponse> items, List<OutboundEvidenceResponse> evidences) {
    public static OutboundDetailResponse from(OutboundReceipt receipt, List<OutboundEvidenceResponse> evidences) {
        return new OutboundDetailResponse(OutboundSummaryResponse.from(receipt), receipt.getNote(),
                receipt.getReviewNote(), receipt.getItems().stream().map(OutboundItemResponse::from).toList(), evidences);
    }
}
