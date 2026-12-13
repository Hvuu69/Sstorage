package com.backend.Sstorage.inventory.outbound.domain;

import com.backend.Sstorage.security.user.AppUser;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "outbound_evidences", schema = "public")
public class OutboundEvidence {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "outbound_id", nullable = false)
    private OutboundReceipt outbound;

    @Enumerated(EnumType.STRING)
    @Column(name = "evidence_type", nullable = false, length = 30)
    private EvidenceType evidenceType;

    @Column(name = "storage_path", nullable = false, columnDefinition = "text")
    private String storagePath;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "file_size", nullable = false)
    private long fileSize;

    @Column(columnDefinition = "text")
    private String note;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "uploaded_by", nullable = false)
    private AppUser uploadedBy;

    @Column(name = "captured_at")
    private OffsetDateTime capturedAt;

    @CreationTimestamp
    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private OffsetDateTime uploadedAt;

    protected OutboundEvidence() {
    }

    public OutboundEvidence(OutboundReceipt outbound, EvidenceType evidenceType, String storagePath,
                            String originalFilename, String contentType, long fileSize, String note,
                            AppUser uploadedBy, OffsetDateTime capturedAt) {
        this.outbound = outbound;
        this.evidenceType = evidenceType;
        this.storagePath = storagePath;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.fileSize = fileSize;
        this.note = note;
        this.uploadedBy = uploadedBy;
        this.capturedAt = capturedAt;
    }

    public UUID getId() { return id; }
    public OutboundReceipt getOutbound() { return outbound; }
    public EvidenceType getEvidenceType() { return evidenceType; }
    public String getStoragePath() { return storagePath; }
    public String getOriginalFilename() { return originalFilename; }
    public String getContentType() { return contentType; }
    public long getFileSize() { return fileSize; }
    public String getNote() { return note; }
    public AppUser getUploadedBy() { return uploadedBy; }
    public OffsetDateTime getCapturedAt() { return capturedAt; }
    public OffsetDateTime getUploadedAt() { return uploadedAt; }
}
