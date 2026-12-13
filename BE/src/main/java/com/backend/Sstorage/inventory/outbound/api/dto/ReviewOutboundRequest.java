package com.backend.Sstorage.inventory.outbound.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReviewOutboundRequest(@NotBlank @Size(max = 2000) String reason) {}
