package com.backend.Sstorage.inventory.outbound.api.dto;

import com.backend.Sstorage.inventory.outbound.domain.DisposalReason;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record CreateDisposalOutboundRequest(
        @NotNull DisposalReason reason,
        @NotBlank @Size(max = 2000) String note,
        @NotEmpty @Size(max = 500) List<@Valid DisposalItemRequest> items
) {}
