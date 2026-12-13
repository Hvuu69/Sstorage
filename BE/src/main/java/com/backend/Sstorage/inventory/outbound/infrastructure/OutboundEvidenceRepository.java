package com.backend.Sstorage.inventory.outbound.infrastructure;

import com.backend.Sstorage.inventory.outbound.domain.EvidenceType;
import com.backend.Sstorage.inventory.outbound.domain.OutboundEvidence;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OutboundEvidenceRepository extends JpaRepository<OutboundEvidence, UUID> {
    @EntityGraph(attributePaths = {"uploadedBy"})
    List<OutboundEvidence> findAllByOutbound_IdOrderByUploadedAtAsc(UUID outboundId);

    @EntityGraph(attributePaths = {"outbound", "uploadedBy"})
    Optional<OutboundEvidence> findByIdAndOutbound_Id(UUID id, UUID outboundId);

    boolean existsByOutbound_IdAndEvidenceType(UUID outboundId, EvidenceType evidenceType);
    long countByOutbound_Id(UUID outboundId);
}
