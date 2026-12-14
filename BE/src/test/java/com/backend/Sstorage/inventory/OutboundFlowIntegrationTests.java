package com.backend.Sstorage.inventory;

import com.backend.Sstorage.category.domain.Category;
import com.backend.Sstorage.category.infrastructure.CategoryRepository;
import com.backend.Sstorage.dealer.domain.Dealer;
import com.backend.Sstorage.dealer.infrastructure.DealerRepository;
import com.backend.Sstorage.dealerrequest.domain.StockRequestStatus;
import com.backend.Sstorage.dealerrequest.infrastructure.StockRequestRepository;
import com.backend.Sstorage.inventory.outbound.infrastructure.OutboundReceiptRepository;
import com.backend.Sstorage.inventory.stocktake.infrastructure.InventoryTransactionRepository;
import com.backend.Sstorage.product.domain.*;
import com.backend.Sstorage.product.infrastructure.*;
import com.backend.Sstorage.security.user.*;
import com.backend.Sstorage.unit.domain.Unit;
import com.backend.Sstorage.unit.infrastructure.UnitRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OutboundFlowIntegrationTests {
    @Autowired MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired UserRoleRepository roleRepository;
    @Autowired UserRepository userRepository;
    @Autowired DealerRepository dealerRepository;
    @Autowired CategoryRepository categoryRepository;
    @Autowired UnitRepository unitRepository;
    @Autowired ProductRepository productRepository;
    @Autowired InventoryBalanceRepository balanceRepository;
    @Autowired StockRequestRepository requestRepository;
    @Autowired OutboundReceiptRepository outboundRepository;
    @Autowired InventoryTransactionRepository transactionRepository;

    private AppUser manager;
    private AppUser staff;
    private AppUser dealerUser;
    private Dealer dealer;
    private Product product;

    @BeforeEach
    void setUp() {
        cleanDatabase();
        UserRole managerRole = roleRepository.save(new UserRole(Role.WAREHOUSE_MANAGER, "Quản lý kho"));
        UserRole staffRole = roleRepository.save(new UserRole(Role.WAREHOUSE_STAFF, "Nhân viên kho"));
        UserRole dealerRole = roleRepository.save(new UserRole(Role.DEALER, "Đại lý"));
        dealer = dealerRepository.save(new Dealer("DL-OUT", "Đại lý xuất kho", null, null, null));
        manager = userRepository.save(new AppUser(managerRole, null, "Manager", "out-manager@example.com", "x", UserStatus.ACTIVE));
        staff = userRepository.save(new AppUser(staffRole, null, "Staff", "out-staff@example.com", "x", UserStatus.ACTIVE));
        dealerUser = userRepository.save(new AppUser(dealerRole, dealer.getId(), "Dealer", "out-dealer@example.com", "x", UserStatus.ACTIVE));
        Category category = categoryRepository.save(new Category("OUT", "Xuất kho", null));
        Unit unit = unitRepository.save(new Unit("EA-OUT", "Cái", "cái"));
        product = productRepository.save(new Product(category, unit, "OUT-001", "Sản phẩm xuất", null));
        InventoryBalance balance = new InventoryBalance(product);
        balance.add(10);
        balanceRepository.saveAndFlush(balance);
    }

    @AfterEach
    void tearDown() { cleanDatabase(); }

    @Test
    void dealerApprovalThenStaffConfirmationUpdatesInventoryExactlyOnce() throws Exception {
        UUID requestId = createApprovedDealerRequest(4);

        mockMvc.perform(get("/api/v1/dealer-requests/approved").with(user(staff)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(requestId.toString()));

        String body = mockMvc.perform(post("/api/v1/exports/dealer").with(user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + requestId + "\",\"note\":\"Chuẩn bị giao\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.outbound.status").value("DRAFT"))
                .andReturn().getResponse().getContentAsString();
        UUID outboundId = UUID.fromString(objectMapper.readTree(body).path("outbound").path("id").asText());
        assertEquals(10, balanceRepository.findById(product.getId()).orElseThrow().getQuantityOnHand());

        mockMvc.perform(post("/api/v1/exports/{id}/confirm", outboundId).with(user(manager)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/exports/{id}/confirm", outboundId).with(user(staff)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outbound.status").value("CONFIRMED"));

        assertEquals(6, balanceRepository.findById(product.getId()).orElseThrow().getQuantityOnHand());
        assertEquals(StockRequestStatus.FULFILLED, requestRepository.findById(requestId).orElseThrow().getStatus());
        assertEquals(1, transactionRepository.count());
        assertEquals(-4, transactionRepository.findAll().get(0).getQuantityDelta());

        mockMvc.perform(post("/api/v1/exports/{id}/confirm", outboundId).with(user(staff)))
                .andExpect(status().isConflict());
        assertEquals(6, balanceRepository.findById(product.getId()).orElseThrow().getQuantityOnHand());
        assertEquals(1, transactionRepository.count());
    }

    @Test
    void disposalRequiresEvidenceManagerApprovalAndCompletionEvidence() throws Exception {
        String body = mockMvc.perform(post("/api/v1/exports/disposals").with(user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"DAMAGED\",\"note\":\"Hàng ngấm nước\",\"items\":[{\"productId\":\""
                                + product.getId() + "\",\"quantity\":2}]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(objectMapper.readTree(body).path("outbound").path("id").asText());

        mockMvc.perform(post("/api/v1/exports/{id}/submit", id).with(user(staff)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("DISPOSAL_EVIDENCE_REQUIRED"));
        uploadEvidence(id, "CONDITION").andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/exports/{id}/submit", id).with(user(staff)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outbound.status").value("PENDING_APPROVAL"));
        mockMvc.perform(post("/api/v1/exports/{id}/approve", id).with(user(staff)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/exports/{id}/approve", id).with(user(manager)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outbound.status").value("APPROVED"));
        mockMvc.perform(post("/api/v1/exports/{id}/confirm", id).with(user(staff)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("DISPOSAL_COMPLETION_EVIDENCE_REQUIRED"));
        uploadEvidence(id, "DISPOSAL_COMPLETED").andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/exports/{id}/confirm", id).with(user(staff)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.outbound.status").value("CONFIRMED"));

        assertEquals(8, balanceRepository.findById(product.getId()).orElseThrow().getQuantityOnHand());
        assertEquals(1, transactionRepository.count());
    }

    @Test
    void insufficientStockRollsBackEntireConfirmation() throws Exception {
        UUID requestId = createApprovedDealerRequest(11);
        String response = mockMvc.perform(post("/api/v1/exports/dealer").with(user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + requestId + "\"}"))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(objectMapper.readTree(response).path("outbound").path("id").asText());
        mockMvc.perform(post("/api/v1/exports/{id}/confirm", id).with(user(staff)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_STOCK"));
        assertEquals(10, balanceRepository.findById(product.getId()).orElseThrow().getQuantityOnHand());
        assertEquals(0, transactionRepository.count());
        assertEquals(StockRequestStatus.APPROVED, requestRepository.findById(requestId).orElseThrow().getStatus());
    }

    @Test
    void disposalReceiptDoesNotHideApprovedDealerRequestsFromStaffQueue() throws Exception {
        UUID requestId = createApprovedDealerRequest(2);
        mockMvc.perform(post("/api/v1/exports/disposals").with(user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"DAMAGED\",\"note\":\"Bao bì rách\",\"items\":[{\"productId\":\""
                                + product.getId() + "\",\"quantity\":1}]}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/dealer-requests/approved").with(user(staff)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(requestId.toString()));
    }

    @Test
    void managerOutboundListFiltersEachStatusIndependently() throws Exception {
        UUID requestId = createApprovedDealerRequest(2);
        String dealerBody = mockMvc.perform(post("/api/v1/exports/dealer").with(user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + requestId + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID dealerOutboundId = UUID.fromString(objectMapper.readTree(dealerBody).path("outbound").path("id").asText());

        String disposalBody = mockMvc.perform(post("/api/v1/exports/disposals").with(user(staff))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"DAMAGED\",\"note\":\"Bao bì rách\",\"items\":[{\"productId\":\""
                                + product.getId() + "\",\"quantity\":1}]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID disposalId = UUID.fromString(objectMapper.readTree(disposalBody).path("outbound").path("id").asText());
        uploadEvidence(disposalId, "CONDITION").andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/exports/{id}/submit", disposalId).with(user(staff)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/exports").param("status", "DRAFT").with(user(manager)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(dealerOutboundId.toString()));
        mockMvc.perform(get("/api/v1/exports").param("status", "PENDING_APPROVAL").with(user(manager)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(disposalId.toString()));
        mockMvc.perform(get("/api/v1/exports").param("status", "CONFIRMED").with(user(manager)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    private UUID createApprovedDealerRequest(long quantity) throws Exception {
        String created = mockMvc.perform(post("/api/v1/dealer-requests").with(user(dealerUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Cần hàng\",\"items\":[{\"productId\":\"" + product.getId()
                                + "\",\"quantity\":" + quantity + "}]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(objectMapper.readTree(created).path("id").asText());
        mockMvc.perform(post("/api/v1/dealer-requests/{id}/approve", id).with(user(manager)))
                .andExpect(status().isOk());
        return id;
    }

    private org.springframework.test.web.servlet.ResultActions uploadEvidence(UUID id, String type) throws Exception {
        byte[] png = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
        MockMultipartFile file = new MockMultipartFile("file", "proof.png", "image/png", png);
        return mockMvc.perform(multipart("/api/v1/exports/{id}/evidences", id).file(file)
                .param("evidenceType", type).with(user(staff)));
    }

    private void cleanDatabase() {
        jdbcTemplate.update("delete from public.inventory_transactions");
        jdbcTemplate.update("delete from public.outbound_evidences");
        jdbcTemplate.update("delete from public.outbound_items");
        jdbcTemplate.update("delete from public.outbound_receipts");
        jdbcTemplate.update("delete from public.stock_request_items");
        jdbcTemplate.update("delete from public.stock_requests");
        jdbcTemplate.update("delete from public.inventory_balances");
        jdbcTemplate.update("delete from public.products");
        jdbcTemplate.update("delete from public.users");
        jdbcTemplate.update("delete from public.roles");
        jdbcTemplate.update("delete from public.dealers");
        jdbcTemplate.update("delete from public.categories");
        jdbcTemplate.update("delete from public.units");
    }
}
