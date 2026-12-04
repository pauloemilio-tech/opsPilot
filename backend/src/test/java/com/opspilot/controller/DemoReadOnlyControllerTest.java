package com.opspilot.controller;

import com.opspilot.ai.AccountAiAnalysisController;
import com.opspilot.ai.AiAnalysisService;
import com.opspilot.ai.dto.AccountAiAnalysis;
import com.opspilot.config.DemoWriteGuard;
import com.opspilot.service.AccountOperationalService;
import com.opspilot.service.AccountService;
import com.opspilot.service.InteractionService;
import com.opspilot.service.OrderService;
import com.opspilot.service.SupportTicketService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = {AccountController.class, OperationalDataController.class, AccountAiAnalysisController.class},
        properties = "opspilot.demo.read-only=true"
)
@Import(DemoWriteGuard.class)
class DemoReadOnlyControllerTest {

    private static final UUID ACCOUNT_ID = UUID.fromString("10000000-0000-0000-0000-000000000001");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountService accountService;

    @MockitoBean
    private AccountOperationalService accountOperationalService;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private SupportTicketService supportTicketService;

    @MockitoBean
    private InteractionService interactionService;

    @MockitoBean
    private AiAnalysisService aiAnalysisService;

    @Test
    void shouldBlockEveryOperationalWrite() throws Exception {
        String accountBody = """
                {"name":"Demo Account","status":"ACTIVE","monthlyRevenue":100,
                 "previousMonthRevenue":90,"engagementScore":80}
                """;
        RequestBuilder[] writes = {
                post("/api/accounts").contentType("application/json").content(accountBody),
                put("/api/accounts/{accountId}", ACCOUNT_ID).contentType("application/json").content(accountBody),
                post("/api/accounts/{accountId}/orders", ACCOUNT_ID).contentType("application/json").content("""
                        {"orderNumber":"ORD-1","amount":100,"status":"PROCESSING",
                         "orderedAt":"2026-09-01T12:00:00Z"}
                        """),
                post("/api/accounts/{accountId}/tickets", ACCOUNT_ID).contentType("application/json").content("""
                        {"subject":"Demo ticket","status":"OPEN","priority":"HIGH",
                         "openedAt":"2026-09-01T12:00:00Z"}
                        """),
                post("/api/accounts/{accountId}/interactions", ACCOUNT_ID).contentType("application/json").content("""
                        {"type":"CALL","summary":"Demo call","occurredAt":"2026-09-01T12:00:00Z"}
                        """)
        };

        for (RequestBuilder write : writes) {
            mockMvc.perform(write).andExpect(status().isForbidden());
        }

        verifyNoInteractions(accountService, orderService, supportTicketService, interactionService);
    }

    @Test
    void shouldAllowAiAnalysisInReadOnlyMode() throws Exception {
        when(aiAnalysisService.analyze(eq(ACCOUNT_ID), any(HttpServletRequest.class)))
                .thenReturn(new AccountAiAnalysis("Demo summary", List.of(), List.of()));

        mockMvc.perform(post("/api/accounts/{accountId}/ai-analysis", ACCOUNT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value("Demo summary"));
    }
}
