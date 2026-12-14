package com.backend.Sstorage.inventory.outbound.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record DisposalItemRequest(@NotNull UUID productId, @Positive long quantity) {}
