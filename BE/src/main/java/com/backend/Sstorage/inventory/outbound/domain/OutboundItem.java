package com.backend.Sstorage.inventory.outbound.domain;

import com.backend.Sstorage.product.domain.Product;
import jakarta.persistence.*;
import org.hibernate.annotations.UuidGenerator;

import java.util.UUID;

@Entity
@Table(name = "outbound_items", schema = "public",
        uniqueConstraints = @UniqueConstraint(columnNames = {"outbound_id", "product_id"}))
public class OutboundItem {
    @Id
    @GeneratedValue
    @UuidGenerator
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "outbound_id", nullable = false)
    private OutboundReceipt outbound;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false)
    private long quantity;

    protected OutboundItem() {
    }

    OutboundItem(OutboundReceipt outbound, Product product, long quantity) {
        if (quantity <= 0) throw new IllegalArgumentException("So luong xuat phai lon hon 0.");
        this.outbound = outbound;
        this.product = product;
        this.quantity = quantity;
    }

    public UUID getId() { return id; }
    public Product getProduct() { return product; }
    public long getQuantity() { return quantity; }
}
