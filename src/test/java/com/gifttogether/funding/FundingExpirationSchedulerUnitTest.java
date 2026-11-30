package com.gifttogether.funding;

import com.gifttogether.funding.domain.Funding;
import com.gifttogether.funding.domain.FundingStatus;
import com.gifttogether.funding.repository.FundingRepository;
import com.gifttogether.funding.scheduler.FundingExpirationScheduler;
import com.gifttogether.funding.service.FundingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.transaction.TransactionSystemException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static com.gifttogether.funding.service.FundingService.ExpirationResult.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(OutputCaptureExtension.class)
class FundingExpirationSchedulerUnitTest {
    private static final Instant INSTANT = Instant.parse("2026-12-01T09:00:00Z");
    private static final LocalDateTime SEOUL = LocalDateTime.parse("2026-12-01T18:00:00");
    private final Clock clock = mock(Clock.class);
    private final FundingRepository repository = mock(FundingRepository.class);
    private final FundingService service = mock(FundingService.class);
    private final FundingExpirationScheduler scheduler = new FundingExpirationScheduler(clock, repository, service);

    @Test
    void keepsProcessingAfterUnknownCommitAndNeverLeaksExceptionData(CapturedOutput output) {
        candidates(1L, 2L, 3L);
        when(clock.instant()).thenReturn(INSTANT, INSTANT.plusSeconds(60));
        when(service.expireFunding(1L, SEOUL)).thenReturn(EXPIRED);
        when(service.expireFunding(2L, SEOUL)).thenThrow(new TransactionSystemException("synthetic-secret"));
        when(service.expireFunding(3L, SEOUL)).thenReturn(EXPIRED);

        scheduler.expireFundings();

        var order = inOrder(repository, service);
        order.verify(repository).findAllByStatusAndExpiredAtLessThanEqual(FundingStatus.OPEN, SEOUL);
        for (long id = 1; id <= 3; id++) order.verify(service).expireFunding(id, SEOUL);
        verifyNoMoreInteractions(service);
        verify(clock).instant();
        assertThat(output).contains("fundingId=2 exceptionType=TransactionSystemException commitConfirmed=false",
                        "nextAttempt=scheduled_requery", "outcome=partial_failure selected=3 committed=2 skipped=0 failed=1")
                .doesNotContain("synthetic-secret", "rolled back");
    }

    @Test
    void countsAllSuccessfulReturns(CapturedOutput output) {
        candidates(1L, 2L);
        when(service.expireFunding(anyLong(), eq(SEOUL))).thenReturn(EXPIRED);
        scheduler.expireFundings();
        assertThat(output).contains("outcome=completed selected=2 committed=2 skipped=0 failed=0");
    }

    @Test
    void separatesAlreadyExpiredFromCommitted(CapturedOutput output) {
        candidates(1L);
        when(service.expireFunding(1L, SEOUL)).thenReturn(SKIPPED_ALREADY_EXPIRED);
        scheduler.expireFundings();
        assertThat(output).contains("outcome=completed selected=1 committed=0 skipped=1 failed=0");
    }

    @Test
    void attemptsEveryCandidateEvenWhenAllFail(CapturedOutput output) {
        candidates(1L, 2L);
        when(service.expireFunding(anyLong(), eq(SEOUL))).thenThrow(new IllegalStateException("synthetic-secret"));
        scheduler.expireFundings();
        verify(service).expireFunding(1L, SEOUL);
        verify(service).expireFunding(2L, SEOUL);
        assertThat(output).contains("outcome=all_failed selected=2 committed=0 skipped=0 failed=2")
                .doesNotContain("synthetic-secret");
    }

    @Test
    void emptyQueryNeverInvokesService(CapturedOutput output) {
        candidates();
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory.getLogger(FundingExpirationScheduler.class);
        var previousLevel = logger.getLevel();
        try {
            logger.setLevel(ch.qos.logback.classic.Level.DEBUG);
            scheduler.expireFundings();
        } finally {
            logger.setLevel(previousLevel);
        }
        verifyNoInteractions(service);
        assertThat(output).contains("outcome=empty selected=0 committed=0 skipped=0 failed=0");
    }

    @Test
    void queryFailureDoesNotReportZeroCandidates(CapturedOutput output) {
        when(clock.instant()).thenReturn(INSTANT);
        when(repository.findAllByStatusAndExpiredAtLessThanEqual(FundingStatus.OPEN, SEOUL))
                .thenThrow(new IllegalStateException("synthetic-secret"));
        scheduler.expireFundings();
        verifyNoInteractions(service);
        assertThat(output).contains("outcome=query_failed exceptionType=IllegalStateException")
                .doesNotContain("synthetic-secret", "selected=", "outcome=empty");
    }

    @Test
    void doesNotSwallowJvmErrors() {
        candidates(1L, 2L);
        var error = new AssertionError("test-only error");
        when(service.expireFunding(1L, SEOUL)).thenThrow(error);
        assertThatThrownBy(scheduler::expireFundings).isSameAs(error);
        verify(service, never()).expireFunding(2L, SEOUL);
    }

    private void candidates(Long... ids) {
        when(clock.instant()).thenReturn(INSTANT);
        List<Funding> results = java.util.Arrays.stream(ids).map(id -> {
            Funding funding = mock(Funding.class);
            when(funding.getId()).thenReturn(id);
            return funding;
        }).toList();
        when(repository.findAllByStatusAndExpiredAtLessThanEqual(FundingStatus.OPEN, SEOUL)).thenReturn(results);
    }
}
