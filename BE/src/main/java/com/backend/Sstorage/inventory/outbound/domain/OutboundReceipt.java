package com.backend.Sstorage.inventory.outbound.domain;

import com.backend.Sstorage.dealerrequest.domain.StockRequest;
import com.backend.Sstorage.product.domain.Product;
import com.backend.Sstorage.security.user.AppUser;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.OffsetDateTime;
import java.util.*;

@Entity
@Table(name = "outbound_receipts", schema = "public")
public class OutboundReceipt {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @Column(name = "receipt_code", nullable = false, unique = true, length = 30)
    private String receiptCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "outbound_type", nullable = false, length = 20)
    private OutboundType outboundType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "request_id")
    private StockRequest request;

    @Enumerated(EnumType.STRING)
    @Column(name = "disposal_reason", length = 30)
    private DisposalReason disposalReason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private AppUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by")
    private AppUser reviewedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "confirmed_by")
    private AppUser confirmedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboundStatus status = OutboundStatus.DRAFT;

    @Column(columnDefinition = "text")
    private String note;

    @Column(name = "review_note", columnDefinition = "text")
    private String reviewNote;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @Column(name = "confirmed_at")
    private OffsetDateTime confirmedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @OneToMany(mappedBy = "outbound", cascade = CascadeType.PERSIST)
    private List<OutboundItem> items = new ArrayList<>();

    protected OutboundReceipt() {
    }

    public static OutboundReceipt dealer(String code, StockRequest request, AppUser creator, String note) {
        OutboundReceipt receipt = new OutboundReceipt();
        receipt.receiptCode = code;
        receipt.outboundType = OutboundType.DEALER;
        receipt.request = Objects.requireNonNull(request);
        receipt.createdBy = Objects.requireNonNull(creator);
        receipt.note = note;
        return receipt;
    }

    public static OutboundReceipt disposal(String code, DisposalReason reason, AppUser creator, String note) {
        OutboundReceipt receipt = new OutboundReceipt();
        receipt.receiptCode = code;
        receipt.outboundType = OutboundType.DISPOSAL;
        receipt.disposalReason = Objects.requireNonNull(reason);
        receipt.createdBy = Objects.requireNonNull(creator);
        receipt.note = note;
        return receipt;
    }

    public void addItem(Product product, long quantity) {
        if (items.stream().anyMatch(item -> item.getProduct().getId().equals(product.getId()))) {
            throw new IllegalArgumentException("San pham bi trung trong phieu xuat.");
        }
        items.add(new OutboundItem(this, product, quantity));
    }

    public void submitForApproval() {
        requireType(OutboundType.DISPOSAL);
        requireStatus(OutboundStatus.DRAFT);
        status = OutboundStatus.PENDING_APPROVAL;
    }

    public void approve(AppUser reviewer, OffsetDateTime at, String note) {
        requireType(OutboundType.DISPOSAL);
        requireStatus(OutboundStatus.PENDING_APPROVAL);
        reviewedBy = Objects.requireNonNull(reviewer);
        reviewedAt = Objects.requireNonNull(at);
        reviewNote = note;
        status = OutboundStatus.APPROVED;
    }

    public void reject(AppUser reviewer, OffsetDateTime at, String reason) {
        requireType(OutboundType.DISPOSAL);
        requireStatus(OutboundStatus.PENDING_APPROVAL);
        reviewedBy = Objects.requireNonNull(reviewer);
        reviewedAt = Objects.requireNonNull(at);
        reviewNote = reason;
        status = OutboundStatus.REJECTED;
    }

    public void confirm(AppUser confirmer, OffsetDateTime at) {
        if (outboundType == OutboundType.DEALER) requireStatus(OutboundStatus.DRAFT);
        else requireStatus(OutboundStatus.APPROVED);
        confirmedBy = Objects.requireNonNull(confirmer);
        confirmedAt = Objects.requireNonNull(at);
        status = OutboundStatus.CONFIRMED;
    }

    public void cancel() {
        if (status != OutboundStatus.DRAFT) {
            throw new IllegalStateException("Chỉ phiếu xuất ở trạng thái nháp mới được hủy.");
        }
        status = OutboundStatus.CANCELLED;
    }

    private void requireType(OutboundType expected) {
        if (outboundType != expected) throw new IllegalStateException("Loai phieu xuat khong hop le.");
    }

    private void requireStatus(OutboundStatus expected) {
        if (status != expected) throw new IllegalStateException("Trang thai phieu xuat khong hop le.");
    }

    public UUID getId() { return id; }
    public String getReceiptCode() { return receiptCode; }
    public OutboundType getOutboundType() { return outboundType; }
    public StockRequest getRequest() { return request; }
    public DisposalReason getDisposalReason() { return disposalReason; }
    public AppUser getCreatedBy() { return createdBy; }
    public AppUser getReviewedBy() { return reviewedBy; }
    public AppUser getConfirmedBy() { return confirmedBy; }
    public OutboundStatus getStatus() { return status; }
    public String getNote() { return note; }
    public String getReviewNote() { return reviewNote; }
    public OffsetDateTime getReviewedAt() { return reviewedAt; }
    public OffsetDateTime getConfirmedAt() { return confirmedAt; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public List<OutboundItem> getItems() { return Collections.unmodifiableList(items); }
}
