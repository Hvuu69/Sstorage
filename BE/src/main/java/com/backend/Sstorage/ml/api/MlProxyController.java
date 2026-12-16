package com.backend.Sstorage.ml.api;

import com.backend.Sstorage.ml.application.MlClientService;
import com.backend.Sstorage.security.user.AppUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/ml")
public class MlProxyController {

    private final MlClientService mlClient;

    public MlProxyController(MlClientService mlClient) {
        this.mlClient = mlClient;
    }

    @GetMapping("/health")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> health() {
        return mlClient.get("/api/ml/health", Map.of());
    }

    @GetMapping("/catalog")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> catalog(@RequestParam Map<String, String> params) {
        return mlClient.get("/api/ml/catalog", params);
    }

    @GetMapping("/models")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER')")
    public ResponseEntity<String> models(@RequestParam Map<String, String> params) {
        return mlClient.get("/api/ml/models", params);
    }

    @GetMapping("/etl/status")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER')")
    public ResponseEntity<String> etlStatus() {
        return mlClient.get("/api/ml/etl/status", Map.of());
    }

    @PostMapping("/etl/run")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER')")
    public ResponseEntity<String> runEtl(@RequestBody(required = false) Map<String, Object> body) {
        return mlClient.post("/api/ml/etl/run", body != null ? body : Map.of());
    }

    @PostMapping("/train")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER')")
    public ResponseEntity<String> train(@RequestBody(required = false) Map<String, Object> body) {
        return mlClient.post("/api/ml/train", body != null ? body : Map.of());
    }

    @GetMapping("/jobs/{jobId}")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER')")
    public ResponseEntity<String> jobStatus(@PathVariable String jobId) {
        return mlClient.get("/api/ml/jobs/" + jobId, Map.of());
    }

    @GetMapping("/forecast")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> forecastGet(@RequestParam Map<String, String> params) {
        return mlClient.get("/api/ml/forecast", params);
    }

    @PostMapping("/forecast")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> forecastPost(@RequestBody Map<String, Object> body) {
        return mlClient.post("/api/ml/forecast", body);
    }

    @GetMapping("/risk-alerts")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> listRiskAlerts(@RequestParam Map<String, String> params) {
        return mlClient.get("/api/ml/risk-alerts", params);
    }

    @PostMapping("/risk-alerts/evaluate")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER')")
    public ResponseEntity<String> evaluateRiskAlerts(@RequestBody(required = false) Map<String, Object> body) {
        return mlClient.post("/api/ml/risk-alerts/evaluate", body != null ? body : Map.of());
    }

    @GetMapping("/live-wms/summary")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> liveWmsSummary() {
        return mlClient.get("/api/ml/live-wms/summary", Map.of());
    }

    @GetMapping("/reports/inventory")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> inventoryReport(@RequestParam Map<String, String> params) {
        return mlClient.get("/api/ml/reports/inventory", params);
    }

    @GetMapping("/chat/sessions")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> listChatSessions(
            @RequestParam Map<String, String> params,
            Authentication authentication
    ) {
        return mlClient.get("/api/ml/chat/sessions", withUserIdQuery(params, authentication));
    }

    @PostMapping("/chat/sessions")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> createChatSession(
            @RequestBody(required = false) Map<String, Object> body,
            Authentication authentication
    ) {
        return mlClient.post("/api/ml/chat/sessions", withUserIdBody(body, authentication));
    }

    @GetMapping("/chat/sessions/{sessionId}")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> getChatSession(
            @PathVariable String sessionId,
            @RequestParam Map<String, String> params,
            Authentication authentication
    ) {
        return mlClient.get("/api/ml/chat/sessions/" + sessionId, withUserIdQuery(params, authentication));
    }

    @PatchMapping("/chat/sessions/{sessionId}")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> updateChatSession(
            @PathVariable String sessionId,
            @RequestBody Map<String, Object> body,
            Authentication authentication
    ) {
        return mlClient.patch("/api/ml/chat/sessions/" + sessionId, withUserIdBody(body, authentication));
    }

    @DeleteMapping("/chat/sessions/{sessionId}")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> deleteChatSession(
            @PathVariable String sessionId,
            @RequestParam Map<String, String> params,
            Authentication authentication
    ) {
        return mlClient.delete("/api/ml/chat/sessions/" + sessionId, withUserIdQuery(params, authentication));
    }

    @GetMapping("/chat/memories")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> listUserMemories(
            @RequestParam Map<String, String> params,
            Authentication authentication
    ) {
        return mlClient.get("/api/ml/chat/memories", withUserIdQuery(params, authentication));
    }

    @PostMapping("/chat/memories")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> upsertUserMemory(
            @RequestBody Map<String, Object> body,
            Authentication authentication
    ) {
        return mlClient.post("/api/ml/chat/memories", withUserIdBody(body, authentication));
    }

    @DeleteMapping("/chat/memories/{memoryId}")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> deleteUserMemory(
            @PathVariable Long memoryId,
            @RequestParam Map<String, String> params,
            Authentication authentication
    ) {
        return mlClient.delete("/api/ml/chat/memories/" + memoryId, withUserIdQuery(params, authentication));
    }

    @PostMapping("/chat")
    @PreAuthorize("hasAnyRole('ADMIN','WAREHOUSE_MANAGER','WAREHOUSE_STAFF')")
    public ResponseEntity<String> chat(
            @RequestBody Map<String, Object> body,
            Authentication authentication
    ) {
        if (authentication == null) {
            return mlClient.post("/api/ml/chat", body);
        }
        return mlClient.post("/api/ml/chat", withUserIdBody(body, authentication));
    }

    private Map<String, String> withUserIdQuery(Map<String, String> params, Authentication authentication) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (params != null) {
            merged.putAll(params);
        }
        String resolved = resolveUserId(authentication, merged.get("user_id"));
        merged.put("user_id", resolved);
        return merged;
    }

    private Map<String, Object> withUserIdBody(Map<String, Object> body, Authentication authentication) {
        Map<String, Object> merged = new LinkedHashMap<>();
        if (body != null) {
            merged.putAll(body);
        }
        Object rawFallback = merged.get("user_id");
        String fallback = rawFallback != null ? String.valueOf(rawFallback) : null;
        merged.put("user_id", resolveUserId(authentication, fallback));
        return merged;
    }

    private String resolveUserId(Authentication authentication, String fallback) {
        if (authentication != null) {
            Object principal = authentication.getPrincipal();
            if (principal instanceof AppUser appUser && appUser.getId() != null) {
                return appUser.getId().toString();
            }
            if (authentication.getName() != null && !authentication.getName().isBlank()) {
                return authentication.getName();
            }
        }
        if (fallback != null && !fallback.isBlank()) {
            return fallback;
        }
        return "anonymous";
    }
}
