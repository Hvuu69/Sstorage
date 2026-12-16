package com.backend.Sstorage.inventory.api.application;

import com.backend.Sstorage.common.audit.AuditEvent;
import com.backend.Sstorage.common.audit.AuditPort;
import com.backend.Sstorage.common.audit.CurrentActorProvider;

import com.backend.Sstorage.product.domain.InventoryBalance;

import com.backend.Sstorage.inventory.api.domain.*;
import com.backend.Sstorage.inventory.api.dto.VoucherLineRequest;
import com.backend.Sstorage.inventory.api.infrastructure.InventoryVoucherRepository;

import com.backend.Sstorage.product.infrastructure.InventoryBalanceRepository;
import com.backend.Sstorage.product.infrastructure.ProductRepository;

import jakarta.transaction.Transactional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class InventoryVoucherService {

    private final InventoryVoucherRepository voucherRepository;
    private final ProductRepository productRepository;
    private final InventoryBalanceRepository balanceRepository;

    private final AuditPort auditPort;
    private final CurrentActorProvider actorProvider;

    public InventoryVoucherService(
            InventoryVoucherRepository voucherRepository,
            ProductRepository productRepository,
            InventoryBalanceRepository balanceRepository,
            AuditPort auditPort,
            CurrentActorProvider actorProvider
    ) {
        this.voucherRepository = voucherRepository;
        this.productRepository = productRepository;
        this.balanceRepository = balanceRepository;
        this.auditPort = auditPort;
        this.actorProvider = actorProvider;
    }

    /**
     * Lấy danh sách phiếu theo loại INBOUND / OUTBOUND.
     */
    public Page<InventoryVoucher> listVouchers(
            VoucherType type,
            Pageable pageable
    ) {
        return voucherRepository.findByType(type, pageable);
    }

    /**
     * Tạo phiếu nhập hoặc xuất.
     */
    @Transactional
    public InventoryVoucher createVoucher(
            VoucherType type,
            String partnerName,
            String note,
            List<VoucherLineRequest> linesDto
    ) {

        String prefix =
                (type == VoucherType.INBOUND)
                        ? "PN-"
                        : "PX-";

        String code =
                prefix + System.currentTimeMillis();

        InventoryVoucher voucher =
                new InventoryVoucher(
                        UUID.randomUUID(),
                        code,
                        type,
                        partnerName,
                        note
                );

        for (VoucherLineRequest dto : linesDto) {

            var product =
                    productRepository.findById(dto.productId())
                            .orElseThrow(() ->
                                    new RuntimeException(
                                            "Sản phẩm không tồn tại"
                                    )
                            );

            voucher.addLine(
                    new VoucherLine(
                            UUID.randomUUID(),
                            product,
                            dto.quantity()
                    )
            );
        }

        InventoryVoucher saved =
                voucherRepository.save(voucher);

        audit(
                "INVENTORY_VOUCHER_CREATED",
                saved,
                null,
                snapshot(saved)
        );

        return saved;
    }

    /**
     * Hoàn tất phiếu nhập / xuất.
     */
    @Transactional
    public void completeVoucher(UUID voucherId) {

        InventoryVoucher voucher =
                voucherRepository.findById(voucherId)
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Không tìm thấy phiếu"
                                )
                        );

        Map<String, Object> oldValues =
                snapshot(voucher);

        voucher.complete();

        for (VoucherLine line : voucher.getLines()) {

            InventoryBalance balance =
                    balanceRepository.findById(
                            line.getProduct().getId()
                    ).orElseThrow(() ->
                            new RuntimeException(
                                    "Không tìm thấy tồn kho"
                            )
                    );

            if (voucher.getType() == VoucherType.INBOUND) {

                balance.add(line.getQuantity());

            } else {

                if (balance.getQuantityOnHand()
                        < line.getQuantity()) {

                    throw new RuntimeException(
                            "Không đủ tồn kho để xuất"
                    );
                }

                balance.subtract(line.getQuantity());
            }

            balanceRepository.save(balance);
        }

        voucherRepository.save(voucher);

        String action =
                voucher.getType() == VoucherType.INBOUND
                        ? "INBOUND_VOUCHER_COMPLETED"
                        : "OUTBOUND_VOUCHER_COMPLETED";

        audit(
                action,
                voucher,
                oldValues,
                snapshot(voucher)
        );
    }

    /**
     * Hủy phiếu chưa hoàn tất.
     */
    @Transactional
    public void cancelVoucher(UUID voucherId) {

        InventoryVoucher voucher =
                voucherRepository.findById(voucherId)
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "Không tìm thấy phiếu"
                                )
                        );

        if (voucher.isCompleted()) {
            throw new RuntimeException(
                    "Không thể hủy phiếu đã hoàn tất"
            );
        }

        Map<String, Object> oldValues =
                snapshot(voucher);

        voucher.cancel();

        voucherRepository.save(voucher);

        audit(
                "INVENTORY_VOUCHER_CANCELLED",
                voucher,
                oldValues,
                snapshot(voucher)
        );
    }

    /**
     * Lưu thông tin nghiệp vụ để phục vụ truy vết.
     */
    private Map<String, Object> snapshot(
            InventoryVoucher voucher
    ) {

        Map<String, Object> values =
                new LinkedHashMap<>();

        values.put(
                "voucherCode",
                voucher.getVoucherCode()
        );

        values.put(
                "type",
                voucher.getType() == null
                        ? null
                        : voucher.getType().name()
        );

        values.put(
                "status",
                voucher.getStatus() == null
                        ? null
                        : voucher.getStatus().name()
        );

        values.put(
                "partner",
                voucher.getPartnerName()
        );

        values.put(
                "itemCount",
                voucher.getLines().size()
        );

        values.put(
                "totalQuantity",
                voucher.getTotalQuantity()
        );

        return values;
    }

    /**
     * Ghi nhật ký và phát thông báo nghiệp vụ.
     */
    private void audit(
            String action,
            InventoryVoucher voucher,
            Map<String, Object> oldValues,
            Map<String, Object> newValues
    ) {

        auditPort.record(
                new AuditEvent(
                        action,
                        "INVENTORY_VOUCHER",
                        voucher.getId(),
                        actorProvider.currentActor(),
                        oldValues,
                        newValues
                )
        );
    }
}