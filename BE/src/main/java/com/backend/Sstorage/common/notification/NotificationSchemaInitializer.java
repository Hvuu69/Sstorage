
package com.backend.Sstorage.common.notification;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class NotificationSchemaInitializer implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;
    private final Environment environment;

    public NotificationSchemaInitializer(JdbcTemplate jdbcTemplate, Environment environment) {
        this.jdbcTemplate = jdbcTemplate;
        this.environment = environment;
    }

    @Override
    public void run(ApplicationArguments args) {
        createTables();
        addSourceColumns();
        createIndexes();

        // H2 backs API integration tests; create tables, but skip PostgreSQL-only backfills.
        if (java.util.Arrays.asList(environment.getActiveProfiles()).contains("test")) return;

        backfillInboundReceipts();
        backfillInventoryVouchers();
        backfillInventoryTransactions();
        backfillAuditLogs();
    }

    private void createTables() {

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS public.warehouse_notifications (
                    id UUID PRIMARY KEY,
                    title VARCHAR(180) NOT NULL,
                    message TEXT NOT NULL,
                    notification_type VARCHAR(40) NOT NULL,
                    entity_type VARCHAR(80),
                    entity_id UUID,
                    actor VARCHAR(254),
                    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS public.warehouse_notification_reads (
                    notification_id UUID NOT NULL
                        REFERENCES public.warehouse_notifications(id)
                        ON DELETE CASCADE,

                    user_id UUID NOT NULL
                        REFERENCES public.users(id)
                        ON DELETE CASCADE,

                    read_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),

                    PRIMARY KEY (notification_id, user_id)
                )
                """);
    }

    private void addSourceColumns() {

        jdbcTemplate.execute("""
                ALTER TABLE public.warehouse_notifications
                ADD COLUMN IF NOT EXISTS source_audit_id UUID
                """);

        jdbcTemplate.execute("""
                ALTER TABLE public.warehouse_notifications
                ADD COLUMN IF NOT EXISTS source_transaction_id UUID
                """);

        jdbcTemplate.execute("""
                ALTER TABLE public.warehouse_notifications
                ADD COLUMN IF NOT EXISTS source_inbound_receipt_id UUID
                """);

        jdbcTemplate.execute("""
                ALTER TABLE public.warehouse_notifications
                ADD COLUMN IF NOT EXISTS source_voucher_id UUID
                """);
    }

    private void createIndexes() {

        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS ix_warehouse_notifications_created
                ON public.warehouse_notifications (created_at DESC)
                """);

        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS ix_warehouse_notification_reads_user
                ON public.warehouse_notification_reads (user_id, read_at DESC)
                """);

        jdbcTemplate.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS ux_warehouse_notifications_audit
                ON public.warehouse_notifications (source_audit_id)
                """);

        jdbcTemplate.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS ux_warehouse_notifications_transaction
                ON public.warehouse_notifications (source_transaction_id)
                """);

        jdbcTemplate.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS ux_warehouse_notifications_inbound
                ON public.warehouse_notifications (source_inbound_receipt_id)
                """);

        jdbcTemplate.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS ux_warehouse_notifications_voucher
                ON public.warehouse_notifications (source_voucher_id)
                """);
    }

    /**
     * 1. Phiếu nhập kho thật.
     */
    private void backfillInboundReceipts() {

        jdbcTemplate.update("""
                INSERT INTO public.warehouse_notifications (
                    id,
                    title,
                    message,
                    notification_type,
                    entity_type,
                    entity_id,
                    actor,
                    created_at,
                    source_inbound_receipt_id
                )

                SELECT
                    gen_random_uuid(),

                    CASE r.status
                        WHEN 'CONFIRMED' THEN 'Phiếu nhập kho hoàn tất'
                        WHEN 'CANCELLED' THEN 'Phiếu nhập kho đã hủy'
                        ELSE 'Phiếu nhập kho mới'
                    END,

                    CONCAT(
                        'Phiếu nhập ',
                        r.receipt_code,
                        '. Nhà cung cấp: ',
                        s.name,
                        '. Trạng thái: ',
                        r.status,
                        '. Số dòng sản phẩm: ',
                        COUNT(i.id),
                        '. Tổng số lượng: ',
                        COALESCE(SUM(i.quantity), 0),
                        '.'
                    ),

                    'WORKFLOW',
                    'INBOUND_RECEIPT',
                    r.id,

                    COALESCE(
                        confirmer.full_name,
                        creator.full_name,
                        'Không xác định'
                    ),

                    COALESCE(
                        r.confirmed_at,
                        r.updated_at,
                        r.created_at
                    ),

                    r.id

                FROM public.inbound_receipts r

                INNER JOIN public.suppliers s
                    ON s.id = r.supplier_id

                INNER JOIN public.users creator
                    ON creator.id = r.created_by

                LEFT JOIN public.users confirmer
                    ON confirmer.id = r.confirmed_by

                LEFT JOIN public.inbound_items i
                    ON i.inbound_id = r.id

                GROUP BY
                    r.id,
                    r.receipt_code,
                    r.status,
                    r.created_at,
                    r.updated_at,
                    r.confirmed_at,
                    s.name,
                    confirmer.full_name,
                    creator.full_name

                ON CONFLICT (source_inbound_receipt_id)
                DO NOTHING
                """);
    }

    /**
     * 2. Phiếu xuất kho thật.
     * Lấy dữ liệu từ inventory_vouchers và voucher_lines,
     * đúng với chức năng GET /api/v1/exports hiện tại.
     */
    private void backfillInventoryVouchers() {

        jdbcTemplate.update("""
                INSERT INTO public.warehouse_notifications (
                    id,
                    title,
                    message,
                    notification_type,
                    entity_type,
                    entity_id,
                    actor,
                    created_at,
                    source_voucher_id
                )

                SELECT
                    gen_random_uuid(),

                    CASE
                        WHEN v.status = 'COMPLETED'
                            AND v.type = 'OUTBOUND'
                            THEN 'Phiếu xuất kho hoàn tất'

                        WHEN v.status = 'COMPLETED'
                            AND v.type = 'INBOUND'
                            THEN 'Phiếu nhập kho hoàn tất'

                        WHEN v.status = 'CANCELLED'
                            THEN 'Phiếu kho đã hủy'

                        WHEN v.type = 'OUTBOUND'
                            THEN 'Phiếu xuất kho mới'

                        ELSE 'Phiếu nhập kho mới'
                    END,

                    CONCAT(
                        'Mã phiếu: ',
                        v.voucher_code,
                        '. Loại phiếu: ',
                        v.type,
                        '. Đối tác: ',
                        COALESCE(v.partner_name, 'Không xác định'),
                        '. Trạng thái: ',
                        v.status,
                        '. Số dòng sản phẩm: ',
                        COUNT(vl.id),
                        '. Tổng số lượng: ',
                        COALESCE(SUM(vl.quantity), 0),
                        '.'
                    ),

                    'WORKFLOW',
                    'INVENTORY_VOUCHER',
                    v.id,

                    COALESCE(
                        latest_audit.actor,
                        'Không lưu trong chứng từ'
                    ),

                    COALESCE(v.completed_at, v.created_at),

                    v.id

                FROM public.inventory_vouchers v

                LEFT JOIN public.voucher_lines vl
                    ON vl.voucher_id = v.id

                LEFT JOIN LATERAL (
                    SELECT a.actor
                    FROM public.audit_logs a
                    WHERE a.entity_id::text = v.id::text
                    ORDER BY a.created_at DESC
                    LIMIT 1
                ) latest_audit ON TRUE

                GROUP BY
                    v.id,
                    v.voucher_code,
                    v.type,
                    v.status,
                    v.partner_name,
                    v.created_at,
                    v.completed_at,
                    latest_audit.actor

                ON CONFLICT (source_voucher_id)
                DO NOTHING
                """);
    }

    /**
     * 3. Biến động tồn kho thật.
     */
    private void backfillInventoryTransactions() {

        jdbcTemplate.update("""
                INSERT INTO public.warehouse_notifications (
                    id,
                    title,
                    message,
                    notification_type,
                    entity_type,
                    entity_id,
                    actor,
                    created_at,
                    source_transaction_id
                )

                SELECT
                    gen_random_uuid(),

                    CASE
                        WHEN ii.id IS NOT NULL
                            THEN 'Nhập kho đã được ghi nhận'
                        WHEN oi.id IS NOT NULL
                            THEN 'Xuất kho đã được ghi nhận'
                        ELSE 'Điều chỉnh tồn kho sau kiểm kê'
                    END,

                    CASE
                        WHEN ii.id IS NOT NULL THEN
                            CONCAT(
                                'Phiếu nhập ',
                                COALESCE(ir.receipt_code, 'không xác định'),
                                ': nhập ',
                                it.quantity_delta,
                                ' ',
                                COALESCE(u.symbol, ''),
                                ' ',
                                p.name,
                                ' (SKU ',
                                p.sku,
                                ').'
                            )

                        WHEN oi.id IS NOT NULL THEN
                            CONCAT(
                                'Phiếu xuất ',
                                COALESCE(orr.receipt_code, 'không xác định'),
                                ': xuất ',
                                ABS(it.quantity_delta),
                                ' ',
                                COALESCE(u.symbol, ''),
                                ' ',
                                p.name,
                                ' (SKU ',
                                p.sku,
                                ').'
                            )

                        ELSE
                            CONCAT(
                                'Phiên kiểm kê ',
                                COALESCE(st.stocktake_code, 'không xác định'),
                                ': điều chỉnh ',
                                CASE
                                    WHEN it.quantity_delta > 0 THEN 'tăng '
                                    ELSE 'giảm '
                                END,
                                ABS(it.quantity_delta),
                                ' ',
                                COALESCE(u.symbol, ''),
                                ' ',
                                p.name,
                                ' (SKU ',
                                p.sku,
                                ').'
                            )
                    END,

                    CASE
                        WHEN it.stocktake_item_id IS NOT NULL
                            THEN 'STOCKTAKE'
                        ELSE 'WORKFLOW'
                    END,

                    CASE
                        WHEN ii.id IS NOT NULL THEN 'INBOUND_RECEIPT'
                        WHEN oi.id IS NOT NULL THEN 'INVENTORY_VOUCHER'
                        ELSE 'STOCKTAKE'
                    END,

                    COALESCE(ir.id, orr.id, st.id),

                    COALESCE(
                        inbound_confirmer.full_name,
                        inbound_creator.full_name,
                        outbound_confirmer.full_name,
                        outbound_creator.full_name,
                        stocktake_approver.full_name,
                        stocktake_counter.full_name,
                        'Hệ thống'
                    ),

                    it.created_at,
                    it.id

                FROM public.inventory_transactions it

                INNER JOIN public.products p
                    ON p.id = it.product_id

                LEFT JOIN public.units u
                    ON u.id = p.unit_id

                LEFT JOIN public.inbound_items ii
                    ON ii.id = it.inbound_item_id

                LEFT JOIN public.inbound_receipts ir
                    ON ir.id = ii.inbound_id

                LEFT JOIN public.users inbound_confirmer
                    ON inbound_confirmer.id = ir.confirmed_by

                LEFT JOIN public.users inbound_creator
                    ON inbound_creator.id = ir.created_by

                LEFT JOIN public.outbound_items oi
                    ON oi.id = it.outbound_item_id

                LEFT JOIN public.outbound_receipts orr
                    ON orr.id = oi.outbound_id

                LEFT JOIN public.users outbound_confirmer
                    ON outbound_confirmer.id = orr.confirmed_by

                LEFT JOIN public.users outbound_creator
                    ON outbound_creator.id = orr.created_by

                LEFT JOIN public.stocktake_items sti
                    ON sti.id = it.stocktake_item_id

                LEFT JOIN public.stocktakes st
                    ON st.id = sti.stocktake_id

                LEFT JOIN public.users stocktake_approver
                    ON stocktake_approver.id = st.approved_by

                LEFT JOIN public.users stocktake_counter
                    ON stocktake_counter.id = sti.counted_by

                ON CONFLICT (source_transaction_id)
                DO NOTHING
                """);
    }

    /**
     * 4. Nhật ký hoạt động nghiệp vụ thật.
     */
    private void backfillAuditLogs() {

        jdbcTemplate.update("""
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

                SELECT
                    gen_random_uuid(),

                    CASE a.action
                        WHEN 'STOCKTAKE_CREATED'
                            THEN 'Phiên kiểm kê mới'
                        WHEN 'STOCKTAKE_STARTED'
                            THEN 'Kiểm kê đã bắt đầu'
                        WHEN 'STOCKTAKE_ITEM_COUNTED'
                            THEN 'Đã ghi nhận kiểm đếm'
                        WHEN 'STOCKTAKE_SUBMITTED'
                            THEN 'Kết quả kiểm kê đã gửi'
                        WHEN 'STOCKTAKE_RECOUNT_REQUIRED'
                            THEN 'Yêu cầu kiểm đếm lại'
                        WHEN 'STOCKTAKE_APPROVED'
                            THEN 'Kiểm kê đã được duyệt'
                        WHEN 'STOCKTAKE_CANCELLED'
                            THEN 'Phiên kiểm kê đã hủy'

                        WHEN 'STOCK_REQUEST_CREATED'
                            THEN 'Yêu cầu đại lý mới'
                        WHEN 'STOCK_REQUEST_APPROVED'
                            THEN 'Yêu cầu đại lý đã được duyệt'
                        WHEN 'STOCK_REQUEST_REJECTED'
                            THEN 'Yêu cầu đại lý bị từ chối'

                        WHEN 'INVENTORY_ALERT_CREATED'
                            THEN 'Phát sinh cảnh báo tồn kho'
                        WHEN 'INVENTORY_ALERT_ACKNOWLEDGED'
                            THEN 'Cảnh báo đã tiếp nhận'
                        WHEN 'INVENTORY_ALERT_RESOLVED'
                            THEN 'Cảnh báo đã xử lý'
                        WHEN 'INVENTORY_POLICY_UPDATED'
                            THEN 'Chính sách tồn kho được cập nhật'

                        WHEN 'PRODUCT_IDENTIFIER_CREATED'
                            THEN 'Mã QR/Barcode mới'
                        WHEN 'PRODUCT_IDENTIFIER_STATUS_CHANGED'
                            THEN 'Trạng thái mã nhận diện thay đổi'

                        WHEN 'INBOUND_CREATED'
                            THEN 'Phiếu nhập kho mới'
                        WHEN 'INBOUND_UPDATED'
                            THEN 'Phiếu nhập kho được cập nhật'
                        WHEN 'INBOUND_ITEM_SCANNED'
                            THEN 'Đã quét sản phẩm nhập kho'
                        WHEN 'INBOUND_CONFIRMED'
                            THEN 'Phiếu nhập kho hoàn tất'
                        WHEN 'INBOUND_CANCELLED'
                            THEN 'Phiếu nhập kho đã hủy'

                        WHEN 'INVENTORY_VOUCHER_CREATED'
                            THEN 'Phiếu kho mới'
                        WHEN 'INBOUND_VOUCHER_COMPLETED'
                            THEN 'Phiếu nhập kho hoàn tất'
                        WHEN 'OUTBOUND_VOUCHER_COMPLETED'
                            THEN 'Phiếu xuất kho hoàn tất'
                        WHEN 'INVENTORY_VOUCHER_CANCELLED'
                            THEN 'Phiếu kho đã hủy'

                        ELSE 'Hoạt động kho'
                    END,

                    CONCAT(
                        'Hệ thống ghi nhận ',
                        a.action,
                        CASE
                            WHEN a.entity_id IS NOT NULL
                                THEN CONCAT(
                                    '. Mã đối tượng: ',
                                    a.entity_id::text
                                )
                            ELSE ''
                        END,
                        '.'
                    ),

                    CASE
                        WHEN a.action LIKE 'STOCKTAKE_%'
                            THEN 'STOCKTAKE'
                        WHEN a.action LIKE 'INVENTORY_ALERT_%'
                            OR a.action = 'INVENTORY_POLICY_UPDATED'
                            THEN 'INVENTORY'
                        WHEN a.action LIKE 'STOCK_REQUEST_%'
                            THEN 'REQUEST'
                        ELSE 'WORKFLOW'
                    END,

                    a.entity_type,

                    CASE
                        WHEN a.entity_id::text ~*
                            '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
                        THEN a.entity_id::text::uuid
                        ELSE NULL
                    END,

                    COALESCE(a.actor, 'Hệ thống'),
                    a.created_at,
                    a.id

                FROM public.audit_logs a

                WHERE a.action IN (
                    'STOCKTAKE_CREATED',
                    'STOCKTAKE_STARTED',
                    'STOCKTAKE_ITEM_COUNTED',
                    'STOCKTAKE_SUBMITTED',
                    'STOCKTAKE_RECOUNT_REQUIRED',
                    'STOCKTAKE_APPROVED',
                    'STOCKTAKE_CANCELLED',
                    'STOCK_REQUEST_CREATED',
                    'STOCK_REQUEST_APPROVED',
                    'STOCK_REQUEST_REJECTED',
                    'INVENTORY_ALERT_CREATED',
                    'INVENTORY_ALERT_ACKNOWLEDGED',
                    'INVENTORY_ALERT_RESOLVED',
                    'INVENTORY_POLICY_UPDATED',
                    'PRODUCT_IDENTIFIER_CREATED',
                    'PRODUCT_IDENTIFIER_STATUS_CHANGED',
                    'INBOUND_CREATED',
                    'INBOUND_UPDATED',
                    'INBOUND_ITEM_SCANNED',
                    'INBOUND_CONFIRMED',
                    'INBOUND_CANCELLED',
                    'INVENTORY_VOUCHER_CREATED',
                    'INBOUND_VOUCHER_COMPLETED',
                    'OUTBOUND_VOUCHER_COMPLETED',
                    'INVENTORY_VOUCHER_CANCELLED'
                )

                ON CONFLICT (source_audit_id)
                DO NOTHING
                """);
    }
}
