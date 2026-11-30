package com.gifttogether.funding;

import com.gifttogether.common.exception.ConflictException;
import com.gifttogether.funding.domain.Funding;
import com.gifttogether.funding.domain.FundingStatus;
import com.gifttogether.funding.repository.FundingRepository;
import com.gifttogether.funding.scheduler.FundingExpirationScheduler;
import com.gifttogether.funding.service.FundingService;
import com.gifttogether.wallet.repository.WalletRepository;
import com.gifttogether.product.domain.Product;
import com.gifttogether.product.repository.ProductRepository;
import com.gifttogether.user.domain.User;
import com.gifttogether.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;

import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static com.gifttogether.funding.service.FundingService.ExpirationResult.*;

@Import(ManualSchedulingTestConfig.class)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scheduler-test;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "spring.sql.init.mode=never"
})
class FundingExpirationSchedulerTest {

    @Autowired
    FundingExpirationScheduler scheduler;

    @Autowired
    ApplicationContext context;

    @Autowired
    FundingRepository fundingRepository;

    @Autowired
    UserRepository userRepository;

    @Autowired
    ProductRepository productRepository;

    @Test
    void 마감시간이_지난_OPEN_펀딩만_자동으로_만료한다() {

        assertThat(context.getBeansOfType(ScheduledAnnotationBeanPostProcessor.class)).isEmpty();

        // given
        User receiver = userRepository.save(
                new User("scheduler-user", "scheduler@test.com")
        );

        Product product = productRepository.save(
                new Product(
                        "스케줄러 테스트 상품",
                        150_000L,
                        "https://example.com/scheduler.jpg"
                )
        );

        Funding expiredFunding = fundingRepository.save(
                new Funding(
                        receiver,
                        product,
                        LocalDateTime.now(ZoneId.of("Asia/Seoul")).minusMinutes(10),
                        "이미 마감된 펀딩"
                )
        );

        Funding activeFunding = fundingRepository.save(
                new Funding(
                        receiver,
                        product,
                        LocalDateTime.now(ZoneId.of("Asia/Seoul")).plusDays(1),
                        "아직 진행 중인 펀딩"
                )
        );

        // when
        scheduler.expireFundings();

        // then
        Funding expiredResult = fundingRepository
                .findById(expiredFunding.getId())
                .orElseThrow();

        Funding activeResult = fundingRepository
                .findById(activeFunding.getId())
                .orElseThrow();

        assertThat(expiredResult.getStatus())
                .isEqualTo(FundingStatus.EXPIRED);

        assertThat(activeResult.getStatus())
                .isEqualTo(FundingStatus.OPEN);
    }
    @Autowired
    FundingService service;

    @Autowired
    WalletRepository wallets;

    @Test
    void preservesDomainGuardsAndDistinguishesZeroAmountFromAlreadyExpired() {
        LocalDateTime deadline = LocalDateTime.parse("2026-12-01T18:00:00");
        User receiver = userRepository.save(new User("boundary", "boundary@example.test"));
        Product product = productRepository.save(new Product("boundary product", 1000L, null));

        Funding open = fundingRepository.save(new Funding(receiver, product, deadline, "open"));
        Funding completed = new Funding(receiver, product, deadline, "completed");
        completed.contribute(1000L, deadline.minusSeconds(1));
        fundingRepository.save(completed);
        Funding cancelled = new Funding(receiver, product, deadline, "cancelled");
        cancelled.cancel(deadline.minusSeconds(1));
        fundingRepository.save(cancelled);

        assertThatThrownBy(() -> service.expireFunding(open.getId(), deadline.minusNanos(1)))
                .isInstanceOf(ConflictException.class);
        assertThat(service.expireFunding(open.getId(), deadline)).isEqualTo(EXPIRED);
        assertThat(service.expireFunding(open.getId(), deadline.plusSeconds(1))).isEqualTo(SKIPPED_ALREADY_EXPIRED);
        assertThat(wallets.findByUserId(receiver.getId())).isEmpty();

        assertThatThrownBy(() -> service.expireFunding(completed.getId(), deadline)).isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.expireFunding(cancelled.getId(), deadline)).isInstanceOf(ConflictException.class);
        assertThat(fundingRepository.findById(completed.getId()).orElseThrow().getStatus()).isEqualTo(FundingStatus.COMPLETED);
        assertThat(fundingRepository.findById(cancelled.getId()).orElseThrow().getStatus()).isEqualTo(FundingStatus.CANCELLED);
    }
}