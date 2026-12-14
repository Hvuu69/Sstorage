package com.backend.Sstorage.inventory.outbound.api.dto;

import com.backend.Sstorage.inventory.outbound.domain.OutboundItem;
import java.util.UUID;

public record OutboundItemResponse(UUID id, UUID productId, String sku, String productName,
                                   String unitSymbol, long quantity) {
    public static OutboundItemResponse from(OutboundItem item) {
        return new OutboundItemResponse(item.getId(), item.getProduct().getId(), item.getProduct().getSku(),
                item.getProduct().getName(), item.getProduct().getUnitSymbol(), item.getQuantity());
    }
}
