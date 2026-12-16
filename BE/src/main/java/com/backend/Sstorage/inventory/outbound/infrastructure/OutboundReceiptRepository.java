package com.backend.Sstorage.inventory.outbound.infrastructure;

import com.backend.Sstorage.inventory.outbound.domain.OutboundReceipt;
import com.backend.Sstorage.inventory.outbound.domain.OutboundStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface OutboundReceiptRepository extends JpaRepository<OutboundReceipt, UUID>,
        JpaSpecificationExecutor<OutboundReceipt> {

    boolean existsByRequest_IdAndStatusNot(UUID requestId, OutboundStatus status);

    @EntityGraph(attributePaths = {"request", "request.dealer", "createdBy", "reviewedBy", "confirmedBy",
            "items", "items.product", "items.product.unit"})
    @Query("select receipt from OutboundReceipt receipt where receipt.id = :id")
    Optional<OutboundReceipt> findDetailedById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"request", "request.dealer", "items", "items.product", "items.product.unit"})
    @Query("select receipt from OutboundReceipt receipt where receipt.id = :id")
    Optional<OutboundReceipt> findByIdForUpdate(@Param("id") UUID id);
}
