package com.backend.Sstorage.inventory.outbound.application;

import com.backend.Sstorage.common.audit.*;
import com.backend.Sstorage.common.error.*;
import com.backend.Sstorage.dealerrequest.domain.StockRequest;
import com.backend.Sstorage.dealerrequest.domain.StockRequestStatus;
import com.backend.Sstorage.dealerrequest.infrastructure.StockRequestRepository;
import com.backend.Sstorage.inventory.outbound.api.dto.*;
import com.backend.Sstorage.inventory.outbound.domain.*;
import com.backend.Sstorage.inventory.outbound.infrastructure.*;
import com.backend.Sstorage.inventory.stocktake.domain.InventoryTransaction;
import com.backend.Sstorage.inventory.stocktake.infrastructure.InventoryTransactionRepository;
import com.backend.Sstorage.product.domain.*;
import com.backend.Sstorage.product.infrastructure.*;
import com.backend.Sstorage.security.user.*;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.*;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OutboundService {
    private final OutboundReceiptRepository receiptRepository;
    private final OutboundEvidenceRepository evidenceRepository;
    private final StockRequestRepository requestRepository;
    private final ProductRepository productRepository;
    private final InventoryBalanceRepository balanceRepository;
    private final InventoryTransactionRepository transactionRepository;
    private final UserRepository userRepository;
    private final EvidenceStoragePort storage;
    private final JdbcTemplate jdbcTemplate;
    private final AuditPort auditPort;
    private final CurrentActorProvider actorProvider;

    public OutboundService(OutboundReceiptRepository receiptRepository,
                           OutboundEvidenceRepository evidenceRepository,
                           StockRequestRepository requestRepository,
                           ProductRepository productRepository,
                           InventoryBalanceRepository balanceRepository,
                           InventoryTransactionRepository transactionRepository,
                           UserRepository userRepository, EvidenceStoragePort storage,
                           JdbcTemplate jdbcTemplate, AuditPort auditPort,
                           CurrentActorProvider actorProvider) {
        this.receiptRepository = receiptRepository;
        this.evidenceRepository = evidenceRepository;
        this.requestRepository = requestRepository;
        this.productRepository = productRepository;
        this.balanceRepository = balanceRepository;
        this.transactionRepository = transactionRepository;
        this.userRepository = userRepository;
        this.storage = storage;
        this.jdbcTemplate = jdbcTemplate;
        this.auditPort = auditPort;
        this.actorProvider = actorProvider;
    }

    @Transactional
    public OutboundDetailResponse createDealer(CreateDealerOutboundRequest input) {
        AppUser actor = requireRole(Role.WAREHOUSE_STAFF);
        var request = requestRepository.findByIdForUpdate(input.requestId())
                .orElseThrow(() -> new ResourceNotFoundException("STOCK_REQUEST_NOT_FOUND", "Không tìm thấy yêu cầu đại lý."));
        if (request.getStatus() != StockRequestStatus.APPROVED) {
            throw new BusinessConflictException("STOCK_REQUEST_NOT_APPROVED", "Chỉ yêu cầu đã duyệt mới được lập phiếu xuất.");
        }
        if (receiptRepository.existsByRequest_IdAndStatusNot(request.getId(), OutboundStatus.CANCELLED)) {
            throw new BusinessConflictException("ACTIVE_OUTBOUND_EXISTS", "Yêu cầu đã có phiếu xuất chưa hủy.");
        }
        OutboundReceipt receipt = OutboundReceipt.dealer(nextCode(), request, actor, normalize(input.note()));
        request.getItems().forEach(item -> receipt.addItem(item.getProduct(), item.getQuantity()));
        receiptRepository.saveAndFlush(receipt);
        audit("OUTBOUND_DEALER_CREATED", receipt);
        return detail(receipt);
    }

    @Transactional
    public OutboundDetailResponse createDisposal(CreateDisposalOutboundRequest input) {
        AppUser actor = requireRole(Role.WAREHOUSE_STAFF);
        if (input.reason() == DisposalReason.OTHER && input.note().isBlank()) {
            throw new InvalidRequestException("DISPOSAL_NOTE_REQUIRED", "Lý do khác phải có ghi chú.");
        }
        Set<UUID> unique = new HashSet<>();
        if (input.items().stream().anyMatch(item -> !unique.add(item.productId()))) {
            throw new InvalidRequestException("DUPLICATE_OUTBOUND_PRODUCT", "Mỗi sản phẩm chỉ được xuất hiện một lần.");
        }
        Map<UUID, Product> products = productRepository.findAllById(unique).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        if (products.size() != unique.size()) {
            throw new ResourceNotFoundException("PRODUCT_NOT_FOUND", "Một hoặc nhiều sản phẩm không tồn tại.");
        }
        OutboundReceipt receipt = OutboundReceipt.disposal(nextCode(), input.reason(), actor, input.note().trim());
        input.items().forEach(item -> receipt.addItem(products.get(item.productId()), item.quantity()));
        receiptRepository.saveAndFlush(receipt);
        audit("OUTBOUND_DISPOSAL_CREATED", receipt);
        return detail(receipt);
    }

    @Transactional(readOnly = true)
    public Page<OutboundSummaryResponse> list(OutboundType type, OutboundStatus status, Pageable pageable) {
        requireRole(Role.WAREHOUSE_MANAGER, Role.WAREHOUSE_STAFF);
        Specification<OutboundReceipt> spec = (root, query, cb) -> cb.conjunction();
        if (type != null) spec = spec.and((root, query, cb) -> cb.equal(root.get("outboundType"), type));
        if (status != null) spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        return receiptRepository.findAll(spec, pageable).map(OutboundSummaryResponse::from);
    }

    @Transactional(readOnly = true)
    public OutboundDetailResponse get(UUID id) {
        requireRole(Role.WAREHOUSE_MANAGER, Role.WAREHOUSE_STAFF);
        return detail(findDetailed(id));
    }

    @Transactional
    public OutboundDetailResponse submit(UUID id) {
        requireRole(Role.WAREHOUSE_STAFF);
        OutboundReceipt receipt = findForUpdate(id);
        if (receipt.getOutboundType() != OutboundType.DISPOSAL || receipt.getStatus() != OutboundStatus.DRAFT) {
            throw conflict("OUTBOUND_CANNOT_SUBMIT", "Chỉ phiếu xuất hủy nháp mới được gửi duyệt.");
        }
        boolean hasCondition = evidenceRepository.existsByOutbound_IdAndEvidenceType(id, EvidenceType.CONDITION)
                || evidenceRepository.existsByOutbound_IdAndEvidenceType(id, EvidenceType.EXPIRY_LABEL);
        if (!hasCondition) {
            throw conflict("DISPOSAL_EVIDENCE_REQUIRED", "Cần ít nhất một ảnh tình trạng hoặc nhãn hạn sử dụng trước khi gửi duyệt.");
        }
        receipt.submitForApproval();
        receiptRepository.flush();
        audit("OUTBOUND_DISPOSAL_SUBMITTED", receipt);
        return detail(receipt);
    }

    @Transactional
    public OutboundDetailResponse approve(UUID id) {
        AppUser actor = requireRole(Role.WAREHOUSE_MANAGER);
        OutboundReceipt receipt = findForUpdate(id);
        if (receipt.getOutboundType() != OutboundType.DISPOSAL || receipt.getStatus() != OutboundStatus.PENDING_APPROVAL) {
            throw conflict("OUTBOUND_NOT_PENDING_APPROVAL", "Phiếu không ở trạng thái chờ duyệt.");
        }
        receipt.approve(actor, databaseNow(), null);
        receiptRepository.flush();
        audit("OUTBOUND_DISPOSAL_APPROVED", receipt);
        return detail(receipt);
    }

    @Transactional
    public OutboundDetailResponse reject(UUID id, ReviewOutboundRequest input) {
        AppUser actor = requireRole(Role.WAREHOUSE_MANAGER);
        OutboundReceipt receipt = findForUpdate(id);
        if (receipt.getOutboundType() != OutboundType.DISPOSAL || receipt.getStatus() != OutboundStatus.PENDING_APPROVAL) {
            throw conflict("OUTBOUND_NOT_PENDING_APPROVAL", "Phiếu không ở trạng thái chờ duyệt.");
        }
        receipt.reject(actor, databaseNow(), input.reason().trim());
        receiptRepository.flush();
        audit("OUTBOUND_DISPOSAL_REJECTED", receipt);
        return detail(receipt);
    }

    @Transactional
    public OutboundDetailResponse confirm(UUID id) {
        AppUser actor = requireRole(Role.WAREHOUSE_STAFF);
        OutboundReceipt receipt = findForUpdate(id);
        StockRequest requestToFulfill = null;
        if (receipt.getOutboundType() == OutboundType.DEALER) {
            requestToFulfill = requestRepository.findByIdForUpdate(receipt.getRequest().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("STOCK_REQUEST_NOT_FOUND", "Không tìm thấy yêu cầu đại lý."));
            if (receipt.getStatus() != OutboundStatus.DRAFT || requestToFulfill.getStatus() != StockRequestStatus.APPROVED) {
                throw conflict("OUTBOUND_CANNOT_CONFIRM", "Phiếu đại lý hoặc yêu cầu nguồn không còn hợp lệ.");
            }
        } else {
            if (receipt.getStatus() != OutboundStatus.APPROVED) {
                throw conflict("OUTBOUND_NOT_APPROVED", "Phiếu xuất hủy chưa được quản lý duyệt.");
            }
            if (!evidenceRepository.existsByOutbound_IdAndEvidenceType(id, EvidenceType.DISPOSAL_COMPLETED)) {
                throw conflict("DISPOSAL_COMPLETION_EVIDENCE_REQUIRED", "Cần minh chứng hoàn tất tiêu hủy trước khi xác nhận.");
            }
        }

        List<OutboundItem> ordered = receipt.getItems().stream()
                .sorted(Comparator.comparing(item -> item.getProduct().getId())).toList();
        Map<UUID, InventoryBalance> balances = new LinkedHashMap<>();
        for (OutboundItem item : ordered) {
            InventoryBalance balance = balanceRepository.findByProductIdForUpdate(item.getProduct().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("INVENTORY_BALANCE_NOT_FOUND",
                            "Không tìm thấy tồn kho cho " + item.getProduct().getSku() + "."));
            balances.put(item.getProduct().getId(), balance);
        }
        for (OutboundItem item : ordered) {
            if (balances.get(item.getProduct().getId()).getQuantityOnHand() < item.getQuantity()) {
                throw conflict("INSUFFICIENT_STOCK", "Không đủ tồn kho cho sản phẩm " + item.getProduct().getSku() + ".");
            }
        }
        for (OutboundItem item : ordered) {
            balances.get(item.getProduct().getId()).subtract(item.getQuantity());
            transactionRepository.save(InventoryTransaction.outbound(item.getProduct(), item.getId(), item.getQuantity()));
        }
        if (requestToFulfill != null) requestToFulfill.fulfill();
        receipt.confirm(actor, databaseNow());
        balanceRepository.flush();
        transactionRepository.flush();
        receiptRepository.flush();
        audit("OUTBOUND_CONFIRMED", receipt);
        return detail(receipt);
    }

    @Transactional
    public OutboundDetailResponse cancel(UUID id) {
        requireRole(Role.WAREHOUSE_STAFF);
        OutboundReceipt receipt = findForUpdate(id);
        if (receipt.getStatus() != OutboundStatus.DRAFT) {
            throw conflict("OUTBOUND_CANNOT_CANCEL", "Chỉ phiếu nháp mới được hủy.");
        }
        receipt.cancel();
        receiptRepository.flush();
        audit("OUTBOUND_CANCELLED", receipt);
        return detail(receipt);
    }

    @Transactional
    public OutboundEvidenceResponse addEvidence(UUID id, EvidenceType type, String note,
                                                OffsetDateTime capturedAt, MultipartFile file) {
        AppUser actor = requireRole(Role.WAREHOUSE_STAFF);
        OutboundReceipt receipt = findForUpdate(id);
        if (receipt.getStatus() == OutboundStatus.CONFIRMED || receipt.getStatus() == OutboundStatus.CANCELLED
                || receipt.getStatus() == OutboundStatus.REJECTED) {
            throw conflict("OUTBOUND_EVIDENCE_LOCKED", "Không thể thêm minh chứng cho phiếu đã kết thúc.");
        }
        if (evidenceRepository.countByOutbound_Id(id) >= 10) {
            throw conflict("OUTBOUND_EVIDENCE_LIMIT", "Mỗi phiếu chỉ được tối đa 10 tệp minh chứng.");
        }
        EvidenceStoragePort.StoredFile stored;
        try {
            stored = storage.store(id, file);
        } catch (IOException exception) {
            throw new BusinessConflictException("EVIDENCE_STORAGE_FAILED", "Không thể lưu tệp minh chứng.");
        }
        try {
            OutboundEvidence evidence = evidenceRepository.saveAndFlush(new OutboundEvidence(receipt, type,
                    stored.storagePath(), stored.originalFilename(), stored.contentType(), stored.size(),
                    normalize(note), actor, capturedAt));
            audit("OUTBOUND_EVIDENCE_ADDED", receipt);
            return OutboundEvidenceResponse.from(evidence);
        } catch (RuntimeException exception) {
            try { storage.delete(stored.storagePath()); } catch (IOException ignored) { }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public List<OutboundEvidenceResponse> evidences(UUID id) {
        requireRole(Role.WAREHOUSE_MANAGER, Role.WAREHOUSE_STAFF);
        if (!receiptRepository.existsById(id)) throw notFound(id);
        return evidenceRepository.findAllByOutbound_IdOrderByUploadedAtAsc(id).stream()
                .map(OutboundEvidenceResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public EvidenceDownload evidenceContent(UUID outboundId, UUID evidenceId) {
        requireRole(Role.WAREHOUSE_MANAGER, Role.WAREHOUSE_STAFF);
        OutboundEvidence evidence = evidenceRepository.findByIdAndOutbound_Id(evidenceId, outboundId)
                .orElseThrow(() -> new ResourceNotFoundException("OUTBOUND_EVIDENCE_NOT_FOUND", "Không tìm thấy minh chứng."));
        return new EvidenceDownload(storage.load(evidence.getStoragePath()), evidence.getContentType(), evidence.getOriginalFilename());
    }

    @Transactional
    public void deleteEvidence(UUID outboundId, UUID evidenceId) {
        AppUser actor = requireRole(Role.WAREHOUSE_STAFF);
        OutboundReceipt receipt = findForUpdate(outboundId);
        if (receipt.getStatus() != OutboundStatus.DRAFT) {
            throw conflict("OUTBOUND_EVIDENCE_LOCKED", "Chỉ được xóa minh chứng khi phiếu còn nháp.");
        }
        OutboundEvidence evidence = evidenceRepository.findByIdAndOutbound_Id(evidenceId, outboundId)
                .orElseThrow(() -> new ResourceNotFoundException("OUTBOUND_EVIDENCE_NOT_FOUND", "Không tìm thấy minh chứng."));
        if (!evidence.getUploadedBy().getId().equals(actor.getId())) {
            throw new AccessDeniedException("Chỉ người tải lên mới được xóa minh chứng.");
        }
        evidenceRepository.delete(evidence);
        evidenceRepository.flush();
        try { storage.delete(evidence.getStoragePath()); }
        catch (IOException exception) { throw conflict("EVIDENCE_DELETE_FAILED", "Không thể xóa tệp minh chứng."); }
        audit("OUTBOUND_EVIDENCE_DELETED", receipt);
    }

    private OutboundDetailResponse detail(OutboundReceipt receipt) {
        List<OutboundEvidenceResponse> evidences = evidenceRepository
                .findAllByOutbound_IdOrderByUploadedAtAsc(receipt.getId()).stream()
                .map(OutboundEvidenceResponse::from).toList();
        return OutboundDetailResponse.from(receipt, evidences);
    }

    private OutboundReceipt findDetailed(UUID id) {
        return receiptRepository.findDetailedById(id).orElseThrow(() -> notFound(id));
    }
    private OutboundReceipt findForUpdate(UUID id) {
        return receiptRepository.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
    }
    private ResourceNotFoundException notFound(UUID id) {
        return new ResourceNotFoundException("OUTBOUND_NOT_FOUND", "Không tìm thấy phiếu xuất " + id + ".");
    }
    private BusinessConflictException conflict(String code, String message) {
        return new BusinessConflictException(code, message);
    }
    private AppUser requireRole(Role... roles) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new InvalidRequestException("AUTHENTICATED_USER_UNAVAILABLE", "Không xác định được người dùng hiện tại.");
        }
        AppUser user = auth.getPrincipal() instanceof AppUser principal && principal.getId() != null
                ? userRepository.findById(principal.getId()).orElseThrow(() -> new InvalidRequestException(
                        "AUTHENTICATED_USER_UNAVAILABLE", "Không tìm thấy tài khoản hiện tại."))
                : userRepository.findByEmailIgnoreCase(auth.getName()).orElseThrow(() -> new InvalidRequestException(
                        "AUTHENTICATED_USER_UNAVAILABLE", "Không tìm thấy tài khoản hiện tại."));
        Role actual = user.getRole().getCode();
        if (Arrays.stream(roles).noneMatch(role -> role == actual)) {
            throw new AccessDeniedException("Bạn không có quyền thực hiện thao tác này.");
        }
        return user;
    }
    private OffsetDateTime databaseNow() {
        return jdbcTemplate.queryForObject("SELECT CURRENT_TIMESTAMP",
                (rs, row) -> rs.getObject(1, OffsetDateTime.class));
    }
    private String nextCode() {
        return "OUT-" + System.currentTimeMillis() + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
    }
    private String normalize(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private void audit(String action, OutboundReceipt receipt) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("receiptCode", receipt.getReceiptCode());
        values.put("outboundType", receipt.getOutboundType());
        values.put("status", receipt.getStatus());
        values.put("requestId", receipt.getRequest() == null ? null : receipt.getRequest().getId());
        values.put("disposalReason", receipt.getDisposalReason());
        auditPort.record(new AuditEvent(action, "OUTBOUND_RECEIPT", receipt.getId(), actorProvider.currentActor(), null, values));
    }

    public record EvidenceDownload(Resource resource, String contentType, String filename) {}
}
