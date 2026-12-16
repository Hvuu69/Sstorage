
package com.backend.Sstorage.common.notification;

import com.backend.Sstorage.common.audit.AuditEvent;

import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class WarehouseNotificationPublisher {

    private final JdbcTemplate jdbcTemplate;
    private final Environment environment;

    private record Definition(
            String title,
            String message,
            String type
    ) {}

    private static final Map<String, Definition> DEFINITIONS =
            Map.ofEntries(

                    Map.entry("INBOUND_CREATED",
                            new Definition(
                                    "Phiếu nhập kho mới",
                                    "Một phiếu nhập kho đã được tạo.",
                                    "WORKFLOW")),

                    Map.entry("INBOUND_UPDATED",
                            new Definition(
                                    "Phiếu nhập kho được cập nhật",
                                    "Thông tin phiếu nhập kho đã thay đổi.",
                                    "WORKFLOW")),

                    Map.entry("INBOUND_ITEM_SCANNED",
                            new Definition(
                                    "Đã quét sản phẩm",
                                    "Một sản phẩm đã được nhận diện trong phiếu nhập.",
                                    "WORKFLOW")),

                    Map.entry("INBOUND_CONFIRMED",
                            new Definition(
                                    "Nhập kho hoàn tất",
                                    "Phiếu nhập đã được xác nhận và cập nhật tồn kho.",
                                    "WORKFLOW")),

                    Map.entry("INBOUND_CANCELLED",
                            new Definition(
                                    "Phiếu nhập kho đã hủy",
                                    "Một phiếu nhập kho đã bị hủy.",
                                    "WORKFLOW")),

                    Map.entry("INVENTORY_VOUCHER_CREATED",
                            new Definition(
                                    "Phiếu kho mới",
                                    "Một phiếu kho mới đã được lập.",
                                    "WORKFLOW")),

                    Map.entry("INBOUND_VOUCHER_COMPLETED",
                            new Definition(
                                    "Nhập kho hoàn tất",
                                    "Phiếu nhập đã hoàn tất.",
                                    "WORKFLOW")),

                    Map.entry("OUTBOUND_VOUCHER_COMPLETED",
                            new Definition(
                                    "Xuất kho hoàn tất",
                                    "Phiếu xuất đã hoàn tất và cập nhật tồn kho.",
                                    "WORKFLOW")),

                    Map.entry("INVENTORY_VOUCHER_CANCELLED",
                            new Definition(
                                    "Phiếu kho đã hủy",
                                    "Một phiếu kho đã bị hủy.",
                                    "WORKFLOW")),

                    Map.entry("STOCKTAKE_CREATED",
                            new Definition(
                                    "Phiên kiểm kê mới",
                                    "Một phiên kiểm kê mới đã được tạo.",
                                    "STOCKTAKE")),

                    Map.entry("STOCKTAKE_STARTED",
                            new Definition(
                                    "Kiểm kê đã bắt đầu",
                                    "Phiên kiểm kê đã bắt đầu thực hiện.",
                                    "STOCKTAKE")),

                    Map.entry("STOCKTAKE_ITEM_COUNTED",
                            new Definition(
                                    "Đã ghi nhận số đếm",
                                    "Nhân viên đã ghi nhận số lượng kiểm đếm.",
                                    "STOCKTAKE")),

                    Map.entry("STOCKTAKE_SUBMITTED",
                            new Definition(
                                    "Kết quả kiểm kê đã gửi",
                                    "Kết quả kiểm kê đã được gửi để quản lý xem xét.",
                                    "STOCKTAKE")),

                    Map.entry("STOCKTAKE_RECOUNT_REQUIRED",
                            new Definition(
                                    "Yêu cầu kiểm đếm lại",
                                    "Một phiên kiểm kê cần được kiểm đếm lại.",
                                    "STOCKTAKE")),

                    Map.entry("STOCKTAKE_APPROVED",
                            new Definition(
                                    "Kiểm kê đã được duyệt",
                                    "Quản lý đã phê duyệt kết quả kiểm kê.",
                                    "STOCKTAKE")),

                    Map.entry("STOCKTAKE_CANCELLED",
                            new Definition(
                                    "Phiên kiểm kê đã hủy",
                                    "Một phiên kiểm kê đã bị hủy.",
                                    "STOCKTAKE")),

                    Map.entry("STOCK_REQUEST_CREATED",
                            new Definition(
                                    "Yêu cầu đại lý mới",
                                    "Đã tiếp nhận yêu cầu nhận hàng của đại lý.",
                                    "REQUEST")),

                    Map.entry("STOCK_REQUEST_APPROVED",
                            new Definition(
                                    "Yêu cầu đại lý đã duyệt",
                                    "Yêu cầu nhận hàng đã được quản lý phê duyệt.",
                                    "REQUEST")),

                    Map.entry("STOCK_REQUEST_REJECTED",
                            new Definition(
                                    "Yêu cầu đại lý bị từ chối",
                                    "Yêu cầu nhận hàng đã bị từ chối.",
                                    "REQUEST")),

                    Map.entry("INVENTORY_ALERT_CREATED",
                            new Definition(
                                    "Cảnh báo tồn kho mới",
                                    "Hệ thống phát hiện tình trạng tồn kho cần chú ý.",
                                    "INVENTORY")),

                    Map.entry("INVENTORY_ALERT_ACKNOWLEDGED",
                            new Definition(
                                    "Đã tiếp nhận cảnh báo",
                                    "Một cảnh báo tồn kho đã được tiếp nhận.",
                                    "INVENTORY")),

                    Map.entry("INVENTORY_ALERT_RESOLVED",
                            new Definition(
                                    "Cảnh báo đã xử lý",
                                    "Một cảnh báo tồn kho đã được xử lý.",
                                    "INVENTORY")),

                    Map.entry("INVENTORY_POLICY_UPDATED",
                            new Definition(
                                    "Chính sách tồn kho được cập nhật",
                                    "Ngưỡng kiểm soát tồn kho đã thay đổi.",
                                    "INVENTORY")),

                    Map.entry("PRODUCT_IDENTIFIER_CREATED",
                            new Definition(
                                    "Mã QR/Barcode mới",
                                    "Một mã nhận diện sản phẩm đã được tạo.",
                                    "WORKFLOW")),

                    Map.entry("PRODUCT_IDENTIFIER_STATUS_CHANGED",
                            new Definition(
                                    "Trạng thái mã nhận diện thay đổi",
                                    "Trạng thái sử dụng mã QR/Barcode đã được thay đổi.",
                                    "WORKFLOW"))
            );

    public WarehouseNotificationPublisher(
            JdbcTemplate jdbcTemplate,
            Environment environment
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.environment = environment;
    }

    /**
     * Phát thông báo gắn với ID nhật ký nguồn.
     * Mỗi audit event chỉ được phát tối đa một lần.
     */
    @Transactional
    public void publish(
            AuditEvent event,
            UUID sourceAuditId
    ) {

        if (sourceAuditId == null) {
            throw new IllegalArgumentException(
                    "Source audit ID is required."
            );
        }

        Definition definition =
                DEFINITIONS.get(event.action());

        // Không phát thông báo cho các hành động
        // quản trị hoặc kỹ thuật không thuộc nghiệp vụ kho.
        if (definition == null) {
            return;
        }

        String actor =
                event.actor() == null ||
                        event.actor().isBlank()
                        ? "Hệ thống"
                        : event.actor();

        String reference = findReference(
                event.newValues(),
                event.oldValues()
        );

        if (reference.isBlank()
                && event.entityId() != null) {
            reference = "Mã tham chiếu: " + event.entityId() + ".";
        }

        String message =
                definition.message() +
                        (reference.isBlank() ? "" : " " + reference) +
                        " Người thực hiện: " + actor + ".";

        String sql = """
                INSERT INTO public.warehouse_notifications (
                    id,
                    title,
                    message,
                    notification_type,
                    entity_type,
                    entity_id,
                    actor,
                    created_at,
                    source_audit_id
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, NOW(), ?)
                """;
        if (!java.util.Arrays.asList(environment.getActiveProfiles()).contains("test")) {
            sql += " ON CONFLICT (source_audit_id) DO NOTHING";
        }
        jdbcTemplate.update(
                sql,

                UUID.randomUUID(),
                definition.title(),
                message,
                definition.type(),
                event.entityType(),
                event.entityId(),
                actor,
                sourceAuditId
        );
    }

    private String findReference(
            Map<String, Object> newValues,
            Map<String, Object> oldValues
    ) {

        Set<String> keys = Set.of(
                "receiptCode",
                "stocktakeCode",
                "requestCode",
                "sku",
                "productSku"
        );

        if (newValues != null) {
            for (String key : keys) {
                Object value = newValues.get(key);

                if (value != null && !value.toString().isBlank()) {
                    return "Mã: " + value + ".";
                }
            }
        }

        if (oldValues != null) {
            for (String key : keys) {
                Object value = oldValues.get(key);

                if (value != null && !value.toString().isBlank()) {
                    return "Mã: " + value + ".";
                }
            }
        }

        return "";
    }
}
