package com.backend.Sstorage.inventory.outbound.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreateDealerOutboundRequest(
        @NotNull UUID requestId,
        @Size(max = 2000) String note
) {}
