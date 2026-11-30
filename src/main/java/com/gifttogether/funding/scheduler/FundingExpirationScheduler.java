package com.gifttogether.funding.scheduler;

import com.gifttogether.funding.domain.Funding;
import com.gifttogether.funding.domain.FundingTime;
import com.gifttogether.funding.domain.FundingStatus;
import com.gifttogether.funding.repository.FundingRepository;
import com.gifttogether.funding.service.FundingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class FundingExpirationScheduler {

    private final Clock clock;
    private final FundingRepository fundingRepository;
    private final FundingService fundingService;

    @Scheduled(fixedDelay = 60000)
    public void expireFundings() {

        long started = System.nanoTime();
        log.debug("fundingExpiration outcome=started");
        LocalDateTime now = FundingTime.now(clock);

        List<Funding> candidates;
        try {
            candidates = fundingRepository.findAllByStatusAndExpiredAtLessThanEqual(FundingStatus.OPEN, now);
        } catch (RuntimeException e) {
            log.error("fundingExpiration outcome=query_failed exceptionType={} durationMs={}",
                    e.getClass().getSimpleName(), elapsedMillis(started));
            return;
        }

        int committed = 0;
        int skipped = 0;
        int failed = 0;
        for (Funding funding : candidates) {
            Long id = funding.getId();
            try {
                switch (fundingService.expireFunding(id, now)) {
                    case EXPIRED -> committed++;
                    case SKIPPED_ALREADY_EXPIRED -> skipped++;
                }
            } catch (RuntimeException e) {
                failed++;
                log.warn("fundingExpiration fundingId={} exceptionType={} commitConfirmed=false nextAttempt=scheduled_requery",
                        id, e.getClass().getSimpleName());
            }
        }

        int selected = candidates.size();
        long durationMs = elapsedMillis(started);
        String summary = "fundingExpiration outcome={} selected={} committed={} skipped={} failed={} durationMs={}";
        if (selected == 0) {
            log.debug(summary, "empty", selected, committed, skipped, failed, durationMs);
        } else if (failed == selected) {
            log.error(summary, "all_failed", selected, committed, skipped, failed, durationMs);
        } else if (failed > 0) {
            log.warn(summary, "partial_failure", selected, committed, skipped, failed, durationMs);
        } else {
            log.info(summary, "completed", selected, committed, skipped, failed, durationMs);
        }
    }

    private static long elapsedMillis(long started) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }
}
