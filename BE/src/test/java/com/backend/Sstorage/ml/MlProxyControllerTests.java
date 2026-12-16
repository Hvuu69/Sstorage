package com.backend.Sstorage.ml;

import com.backend.Sstorage.ml.api.MlProxyController;
import com.backend.Sstorage.ml.application.MlClientService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MlProxyControllerTests {

    @Test
    void forecastAndChatProxyForwardToMlClientService() {
        MlClientService client = mock(MlClientService.class);
        MlProxyController controller = new MlProxyController(client);

        Map<String, Object> forecastBody = Map.of(
                "sku_id", "P0001",
                "warehouse_id", "S001",
                "horizon_days", 21
        );
        ResponseEntity<String> expectedForecast = ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"horizon_days\":21}");

        when(client.post("/api/ml/forecast", forecastBody)).thenReturn(expectedForecast);
        ResponseEntity<String> actualForecast = controller.forecastPost(forecastBody);

        assertEquals(200, actualForecast.getStatusCode().value());
        assertEquals("{\"horizon_days\":21}", actualForecast.getBody());
        verify(client).post("/api/ml/forecast", forecastBody);

        Map<String, Object> chatBody = Map.of("message", "Dự báo P0001 trong 14 ngày");
        ResponseEntity<String> expectedChat = ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"in_scope\":true}");
        when(client.post("/api/ml/chat", chatBody)).thenReturn(expectedChat);

        ResponseEntity<String> actualChat = controller.chat(chatBody, null);
        assertEquals(200, actualChat.getStatusCode().value());
        assertEquals("{\"in_scope\":true}", actualChat.getBody());
        verify(client).post("/api/ml/chat", chatBody);

        Map<String, String> reportParams = Map.of("horizon_days", "21", "warehouse_id", "MAIN_WMS");
        ResponseEntity<String> expectedReport = ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"system_name\":\"Smart WH\",\"horizon_days\":21}");
        when(client.get("/api/ml/reports/inventory", reportParams)).thenReturn(expectedReport);

        ResponseEntity<String> actualReport = controller.inventoryReport(reportParams);
        assertEquals(200, actualReport.getStatusCode().value());
        assertEquals("{\"system_name\":\"Smart WH\",\"horizon_days\":21}", actualReport.getBody());
        verify(client).get("/api/ml/reports/inventory", reportParams);
    }

    @Test
    void persistentChatSessionAndMemoryEndpointsInjectAuthenticatedUser() {
        MlClientService client = mock(MlClientService.class);
        MlProxyController controller = new MlProxyController(client);
        Authentication auth = new TestingAuthenticationToken("staff@smartwh.vn", "pw", "ROLE_WAREHOUSE_STAFF");

        Map<String, String> expectedListQuery = new LinkedHashMap<>();
        expectedListQuery.put("limit", "20");
        expectedListQuery.put("user_id", "staff@smartwh.vn");
        when(client.get("/api/ml/chat/sessions", expectedListQuery))
                .thenReturn(ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body("{\"sessions\":[]}"));

        ResponseEntity<String> listRes = controller.listChatSessions(Map.of("limit", "20"), auth);
        assertEquals(200, listRes.getStatusCode().value());
        verify(client).get("/api/ml/chat/sessions", expectedListQuery);

        Map<String, Object> expectedPatchBody = new LinkedHashMap<>();
        expectedPatchBody.put("pinned", true);
        expectedPatchBody.put("user_id", "staff@smartwh.vn");
        when(client.patch("/api/ml/chat/sessions/sess-1", expectedPatchBody))
                .thenReturn(ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body("{\"pinned\":true}"));

        ResponseEntity<String> patchRes = controller.updateChatSession("sess-1", Map.of("pinned", true), auth);
        assertEquals(200, patchRes.getStatusCode().value());
        verify(client).patch("/api/ml/chat/sessions/sess-1", expectedPatchBody);

        Map<String, String> expectedDeleteQuery = new LinkedHashMap<>();
        expectedDeleteQuery.put("user_id", "staff@smartwh.vn");
        when(client.delete("/api/ml/chat/sessions/sess-1", expectedDeleteQuery))
                .thenReturn(ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body("{\"deleted\":true}"));

        ResponseEntity<String> delRes = controller.deleteChatSession("sess-1", Map.of(), auth);
        assertEquals(200, delRes.getStatusCode().value());
        verify(client).delete("/api/ml/chat/sessions/sess-1", expectedDeleteQuery);

        Map<String, Object> expectedChatBody = new LinkedHashMap<>();
        expectedChatBody.put("message", "Sản phẩm thứ 3 là gì?");
        expectedChatBody.put("session_id", "sess-1");
        expectedChatBody.put("user_id", "staff@smartwh.vn");
        when(client.post("/api/ml/chat", expectedChatBody))
                .thenReturn(ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body("{\"in_scope\":true}"));

        ResponseEntity<String> chatRes = controller.chat(
                Map.of("message", "Sản phẩm thứ 3 là gì?", "session_id", "sess-1"),
                auth
        );
        assertEquals(200, chatRes.getStatusCode().value());
        verify(client).post("/api/ml/chat", expectedChatBody);
    }
}
