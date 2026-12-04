package com.opspilot.controller;

import com.opspilot.config.DemoWriteGuard;
import com.opspilot.model.Account;
import com.opspilot.model.enums.AccountStatus;
import com.opspilot.service.AccountOperationalService;
import com.opspilot.service.AccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = AccountController.class)
@Import(DemoWriteGuard.class)
class WritableModeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountService accountService;

    @MockitoBean
    private AccountOperationalService accountOperationalService;

    @Test
    void shouldAllowWritesByDefault() throws Exception {
        Account account = mock(Account.class);
        when(account.getId()).thenReturn(UUID.fromString("10000000-0000-0000-0000-000000000001"));
        when(account.getName()).thenReturn("Writable Account");
        when(account.getStatus()).thenReturn(AccountStatus.ACTIVE);
        when(account.getMonthlyRevenue()).thenReturn(new BigDecimal("100"));
        when(account.getPreviousMonthRevenue()).thenReturn(new BigDecimal("90"));
        when(account.getEngagementScore()).thenReturn(80);
        when(account.getCreatedAt()).thenReturn(Instant.parse("2026-09-01T12:00:00Z"));
        when(account.getUpdatedAt()).thenReturn(Instant.parse("2026-09-01T12:00:00Z"));
        when(accountService.create(any())).thenReturn(account);

        mockMvc.perform(post("/api/accounts")
                        .contentType("application/json")
                        .content("""
                                {"name":"Writable Account","status":"ACTIVE","monthlyRevenue":100,
                                 "previousMonthRevenue":90,"engagementScore":80}
                                """))
                .andExpect(status().isCreated());
    }
}
