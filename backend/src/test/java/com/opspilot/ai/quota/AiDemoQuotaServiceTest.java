package com.opspilot.ai.quota;

import com.opspilot.ai.config.AiDemoRateLimitProperties;
import com.opspilot.ai.exception.AiRateLimitExceededException;
import jakarta.persistence.LockModeType;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.repository.Lock;

import java.lang.reflect.Method;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiDemoQuotaServiceTest {

    @Mock
    private AiUsageQuotaRepository repository;

    @Mock
    private HttpServletRequest request;

    private AiDemoRateLimitProperties properties;
    private AiDemoQuotaService service;

    @BeforeEach
    void setUp() {
        properties = new AiDemoRateLimitProperties();
        properties.setEnabled(true);
        properties.setVisitorHashSecret("test-secret");
        service = new AiDemoQuotaService(properties, repository);
    }

    @Test
    void shouldApplyCooldownAfterAVisitorRequest() {
        AiUsageQuota visitor = visitorQuota();
        AiUsageQuota global = globalQuota();
        stubQuotas(visitor, global);

        service.reserveRequest(request);

        assertThatThrownBy(() -> service.reserveRequest(request))
                .isInstanceOf(AiRateLimitExceededException.class)
                .satisfies(error -> {
                    AiRateLimitExceededException exception = (AiRateLimitExceededException) error;
                    assertThat(exception.getMessage()).isEqualTo(AiDemoQuotaService.COOLDOWN_MESSAGE);
                    assertThat(exception.getRetryAfter()).isPositive().isLessThanOrEqualTo(Duration.ofSeconds(30));
                });
        assertThat(visitor.getRequestCount()).isEqualTo(1);
        assertThat(global.getRequestCount()).isEqualTo(1);
    }

    @Test
    void shouldNotApplyFirstVisitorsCooldownToSecondVisitor() {
        AiUsageQuota firstVisitor = visitorQuota();
        AiUsageQuota secondVisitor = AiUsageQuota.forVisitor("second-visitor", LocalDate.now());
        AiUsageQuota global = globalQuota();
        when(repository.findForUpdateByScopeAndVisitor(
                eq(AiUsageQuotaScope.VISITOR), anyString(), any(LocalDate.class)))
                .thenReturn(Optional.of(firstVisitor))
                .thenReturn(Optional.of(secondVisitor));
        when(repository.findGlobalForUpdate(eq(AiUsageQuotaScope.GLOBAL), any(LocalDate.class)))
                .thenReturn(Optional.of(global));
        when(request.getRemoteAddr()).thenReturn("203.0.113.10", "203.0.113.11");

        service.reserveRequest(request);
        assertThatCode(() -> service.reserveRequest(request)).doesNotThrowAnyException();

        assertThat(firstVisitor.hasActiveCooldown(Instant.now())).isTrue();
        assertThat(secondVisitor.getRequestCount()).isEqualTo(1);
        assertThat(global.getRequestCount()).isEqualTo(2);
        assertThat(global.hasActiveCooldown(Instant.now())).isFalse();
    }

    @Test
    void shouldAllowVisitorRequestAfterCooldownExpires() {
        AiUsageQuota visitor = visitorQuota();
        visitor.reserve(Instant.now().minusSeconds(31), Duration.ofSeconds(30));
        AiUsageQuota global = globalQuota();
        stubQuotas(visitor, global);

        assertThatCode(() -> service.reserveRequest(request)).doesNotThrowAnyException();

        assertThat(visitor.getRequestCount()).isEqualTo(2);
        assertThat(visitor.hasActiveCooldown(Instant.now())).isTrue();
        assertThat(global.getRequestCount()).isEqualTo(1);
    }

    @Test
    void shouldRejectVisitorAfterThreeDailyRequestsWithSpecificMessage() {
        AiUsageQuota visitor = visitorQuota();
        reserveWithoutCooldown(visitor, 3);
        AiUsageQuota global = globalQuota();
        stubQuotas(visitor, global);

        assertThatThrownBy(() -> service.reserveRequest(request))
                .isInstanceOf(AiRateLimitExceededException.class)
                .satisfies(error -> {
                    AiRateLimitExceededException exception = (AiRateLimitExceededException) error;
                    assertThat(exception.getMessage())
                            .isEqualTo("You've reached the demo limit of 3 AI analyses for today.");
                    assertThat(exception.getRetryAfter()).isNull();
                });
        assertThat(global.getRequestCount()).isZero();
    }

    @Test
    void shouldRejectAllVisitorsAfterTwentyGlobalRequestsWithSpecificMessage() {
        AiUsageQuota visitor = visitorQuota();
        AiUsageQuota global = globalQuota();
        reserveWithoutCooldown(global, 20);
        stubQuotas(visitor, global);

        assertThatThrownBy(() -> service.reserveRequest(request))
                .isInstanceOf(AiRateLimitExceededException.class)
                .satisfies(error -> {
                    AiRateLimitExceededException exception = (AiRateLimitExceededException) error;
                    assertThat(exception.getMessage()).isEqualTo(AiDemoQuotaService.GLOBAL_DAILY_LIMIT_MESSAGE);
                    assertThat(exception.getRetryAfter()).isNull();
                });
        assertThat(visitor.getRequestCount()).isZero();
    }

    @Test
    void shouldKeepPessimisticWriteLocksOnBothQuotaLookups() throws NoSuchMethodException {
        Method visitorLookup = AiUsageQuotaRepository.class.getMethod(
                "findForUpdateByScopeAndVisitor", AiUsageQuotaScope.class, String.class, LocalDate.class);
        Method globalLookup = AiUsageQuotaRepository.class.getMethod(
                "findGlobalForUpdate", AiUsageQuotaScope.class, LocalDate.class);

        assertThat(visitorLookup.getAnnotation(Lock.class).value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
        assertThat(globalLookup.getAnnotation(Lock.class).value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);
    }

    @Test
    void shouldUseNewPublicDemoDefaults() {
        AiDemoRateLimitProperties defaults = new AiDemoRateLimitProperties();

        assertThat(defaults.getMaxRequestsPerVisitorPerDay()).isEqualTo(3);
        assertThat(defaults.getMaxRequestsPerDay()).isEqualTo(20);
        assertThat(defaults.getCooldownSeconds()).isEqualTo(30);
    }

    private void stubQuotas(AiUsageQuota visitor, AiUsageQuota global) {
        when(request.getRemoteAddr()).thenReturn("203.0.113.10");
        when(repository.findForUpdateByScopeAndVisitor(
                eq(AiUsageQuotaScope.VISITOR), anyString(), any(LocalDate.class)))
                .thenReturn(Optional.of(visitor));
        when(repository.findGlobalForUpdate(eq(AiUsageQuotaScope.GLOBAL), any(LocalDate.class)))
                .thenReturn(Optional.of(global));
    }

    private AiUsageQuota visitorQuota() {
        return AiUsageQuota.forVisitor("visitor", LocalDate.now());
    }

    private AiUsageQuota globalQuota() {
        return AiUsageQuota.forGlobal(LocalDate.now());
    }

    private void reserveWithoutCooldown(AiUsageQuota quota, int count) {
        for (int index = 0; index < count; index++) {
            quota.reserve(Instant.now(), Duration.ZERO);
        }
    }
}
