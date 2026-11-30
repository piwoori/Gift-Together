package com.gifttogether.funding.service;

import java.util.List;
import java.time.Clock;
import java.time.LocalDateTime;

import com.gifttogether.contribution.domain.ContributionStatus;
import com.gifttogether.contribution.repository.ContributionRepository;
import com.gifttogether.common.exception.BadRequestException;
import com.gifttogether.common.exception.ForbiddenException;
import com.gifttogether.funding.domain.Funding;
import com.gifttogether.funding.domain.FundingTime;
import com.gifttogether.funding.dto.FundingCreateRequest;
import com.gifttogether.funding.dto.FundingCreateResponse;
import com.gifttogether.funding.dto.FundingListResponse;
import com.gifttogether.funding.repository.FundingRepository;
import com.gifttogether.product.domain.Product;
import com.gifttogether.product.repository.ProductRepository;
import com.gifttogether.user.domain.User;
import com.gifttogether.user.repository.UserRepository;
import com.gifttogether.wishlist.repository.WishlistItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.gifttogether.funding.dto.FundingDetailResponse;
import com.gifttogether.contribution.domain.Contribution;
import com.gifttogether.contribution.domain.ContributionStatus;
import com.gifttogether.contribution.repository.ContributionRepository;
import com.gifttogether.common.exception.FundingNotFoundException;
import com.gifttogether.payment.domain.Payment;
import com.gifttogether.payment.repository.PaymentRepository;
import com.gifttogether.funding.domain.FundingStatus;
import com.gifttogether.wallet.service.WalletService;

@Service
@RequiredArgsConstructor
public class FundingService {

    private final Clock clock;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final WishlistItemRepository wishlistItemRepository;
    private final FundingRepository fundingRepository;
    private final ContributionRepository contributionRepository;
    private final PaymentRepository paymentRepository;
    private final WalletService walletService;


    @Transactional(readOnly = true)
    public List<FundingListResponse> getMyFundings(Long userId) {

        return fundingRepository
                .findAllByReceiverIdOrderByIdDesc(userId)
                .stream()
                .map(FundingListResponse::from)
                .toList();
    }


    @Transactional(readOnly = true)
    public FundingDetailResponse getFunding(Long fundingId) {

        Funding funding = fundingRepository.findById(fundingId)
                .orElseThrow(FundingNotFoundException::new);

        long participantCount =
                contributionRepository.countByFundingIdAndStatus(
                        fundingId,
                        ContributionStatus.COMPLETED
                );

        return FundingDetailResponse.from(
                funding,
                participantCount
        );
    }

    @Transactional
    public FundingCreateResponse createFunding(
            Long userId,
            FundingCreateRequest request
    ) {
        LocalDateTime now = FundingTime.now(clock);
        if (request.expiredAt() == null ||
                !request.expiredAt().isAfter(now)) {
            throw new BadRequestException(
                    "펀딩 마감일은 현재보다 미래여야 합니다."
            );
        }

        User user = userRepository.findById(userId)
                .orElseThrow(FundingNotFoundException::new);

        String message = request.message();
        if (message != null && message.codePointCount(0, message.length()) > 500) {
            throw new BadRequestException("메시지는 500자 이하여야 합니다.");
        }

        boolean exists = wishlistItemRepository
                .existsByUserIdAndProductId(userId, request.productId());

        if (!exists) {
            throw new BadRequestException("위시리스트에 없는 상품입니다.");
        }

        Product product = productRepository.findById(request.productId())
                .orElseThrow(FundingNotFoundException::new);

        Funding funding = new Funding(
                user,
                product,
                request.expiredAt(),
                request.message(),
                now
        );

        Funding savedFunding = fundingRepository.save(funding);

        return FundingCreateResponse.from(savedFunding);
    }

    @Transactional
    public void cancelFunding(Long fundingId, Long userId) {

        Funding funding = fundingRepository.findByIdWithLock(fundingId)
                .orElseThrow(FundingNotFoundException::new);

        if (!funding.getReceiver().getId().equals(userId)) {
            throw new ForbiddenException("펀딩 생성자만 취소할 수 있습니다.");
        }

        LocalDateTime now = FundingTime.now(clock);
        funding.cancel(now);

        List<Contribution> contributions =
                contributionRepository.findAllByFundingIdAndStatus(
                        fundingId,
                        ContributionStatus.COMPLETED
                );

        for (Contribution contribution : contributions) {

            Payment payment = paymentRepository
                    .findByContributionId(contribution.getId())
                    .orElseThrow(FundingNotFoundException::new);

            payment.cancel(now);
            contribution.refund(now);
        }
    }

    public enum ExpirationResult {
        EXPIRED,
        SKIPPED_ALREADY_EXPIRED
    }

    @Transactional
    public ExpirationResult expireFunding(Long fundingId, LocalDateTime now) {

        Funding funding = fundingRepository.findByIdWithLock(fundingId)
                .orElseThrow(FundingNotFoundException::new);

        if (funding.getStatus() == FundingStatus.EXPIRED) {
            return ExpirationResult.SKIPPED_ALREADY_EXPIRED;
        }

        funding.expire(now);

        Long amount = funding.getCurrentAmount();

        if (amount != 0) {
            walletService.creditExpiredFunding(funding, amount);
        }
        return ExpirationResult.EXPIRED;
    }
}