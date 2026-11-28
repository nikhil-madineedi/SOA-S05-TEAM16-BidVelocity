package com.klef.soa.ms.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.klef.soa.ms.dto.AuctionEntryRequest;
import com.klef.soa.ms.dto.AuctionEntryResponse;
import com.klef.soa.ms.dto.WalletResponse;
import com.klef.soa.ms.entity.AuctionEntryPass;
import com.klef.soa.ms.entity.Wallet;
import com.klef.soa.ms.exception.UnauthorizedException;
import com.klef.soa.ms.repository.AuctionEntryPassRepository;
import com.klef.soa.ms.repository.WalletRepository;
import com.klef.soa.ms.security.PaymentPrincipal;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class WalletServiceImpl implements WalletService {

    private static final BigDecimal ENTRY_DEPOSIT_RATE = new BigDecimal("0.25");

    private final WalletRepository walletRepository;
    private final AuctionEntryPassRepository passRepository;

    @Override
    @Transactional
    public WalletResponse deposit(BigDecimal amount) {
        Long userId = requireAuthenticatedUserId();
        Wallet wallet = getOrCreateWallet(userId);
        wallet.setAvailableBalance(wallet.getAvailableBalance().add(amount));
        wallet.setUpdatedAt(LocalDateTime.now());
        Wallet saved = walletRepository.save(wallet);
        return toWalletResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public WalletResponse getMyWallet() {
        Long userId = requireAuthenticatedUserId();
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseGet(() -> Wallet.builder()
                        .userId(userId)
                        .availableBalance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                        .lockedBalance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                        .updatedAt(LocalDateTime.now())
                        .build());
        return toWalletResponse(wallet);
    }

    @Override
    @Transactional
    public AuctionEntryResponse ensureAuctionEntryPass(AuctionEntryRequest request) {
        Long userId = requireAuthenticatedUserId();
        Wallet wallet = getOrCreateWallet(userId);

        Optional<AuctionEntryPass> existingOpt = passRepository.findByAuctionIdAndUserId(request.getAuctionId(), userId);
        if (existingOpt.isPresent() && "ACTIVE".equalsIgnoreCase(existingOpt.get().getStatus())) {
            AuctionEntryPass existing = existingOpt.get();
            return AuctionEntryResponse.builder()
                    .id(existing.getId())
                    .auctionId(existing.getAuctionId())
                    .userId(existing.getUserId())
                    .depositAmount(existing.getDepositAmount())
                    .status(existing.getStatus())
                    .availableBalance(wallet.getAvailableBalance())
                    .lockedBalance(wallet.getLockedBalance())
                    .message("Auction entry pass already active. Unlimited bids allowed for this auction.")
                    .build();
        }

        BigDecimal requiredDeposit = request.getStartingPrice()
                .multiply(ENTRY_DEPOSIT_RATE)
                .setScale(2, RoundingMode.HALF_UP);

        if (wallet.getAvailableBalance().compareTo(requiredDeposit) < 0) {
            throw new IllegalArgumentException(
                    "Insufficient wallet balance for 25% auction entry deposit. Required: "
                            + requiredDeposit + ", Available: " + wallet.getAvailableBalance());
        }

        wallet.setAvailableBalance(wallet.getAvailableBalance().subtract(requiredDeposit));
        wallet.setLockedBalance(wallet.getLockedBalance().add(requiredDeposit));
        wallet.setUpdatedAt(LocalDateTime.now());
        Wallet updatedWallet = walletRepository.save(wallet);

        LocalDateTime now = LocalDateTime.now();
        AuctionEntryPass pass = existingOpt.orElseGet(() -> AuctionEntryPass.builder()
                .auctionId(request.getAuctionId())
                .userId(userId)
                .createdAt(now)
                .build());
        pass.setDepositAmount(requiredDeposit);
        pass.setStatus("ACTIVE");
        pass.setUpdatedAt(now);
        AuctionEntryPass savedPass = passRepository.save(pass);

        return AuctionEntryResponse.builder()
                .id(savedPass.getId())
                .auctionId(savedPass.getAuctionId())
                .userId(savedPass.getUserId())
                .depositAmount(savedPass.getDepositAmount())
                .status(savedPass.getStatus())
                .availableBalance(updatedWallet.getAvailableBalance())
                .lockedBalance(updatedWallet.getLockedBalance())
                .message("25% auction entry deposit locked. Auction entry pass activated.")
                .build();
    }

    @Override
    @Transactional
    public void settleOnWinnerPayment(Long auctionId, Long winnerId) {
        List<AuctionEntryPass> activePasses = passRepository.findByAuctionIdAndStatus(auctionId, "ACTIVE");
        LocalDateTime now = LocalDateTime.now();

        for (AuctionEntryPass pass : activePasses) {
            Wallet wallet = getOrCreateWallet(pass.getUserId());
            BigDecimal lockedRelease = pass.getDepositAmount().min(wallet.getLockedBalance());
            wallet.setLockedBalance(wallet.getLockedBalance().subtract(lockedRelease));

            if (pass.getUserId().equals(winnerId)) {
                pass.setStatus("SETTLED");
            } else {
                wallet.setAvailableBalance(wallet.getAvailableBalance().add(pass.getDepositAmount()));
                pass.setStatus("REFUNDED");
            }

            wallet.setUpdatedAt(now);
            pass.setUpdatedAt(now);
            walletRepository.save(wallet);
            passRepository.save(pass);
        }
    }

    @Override
    @Transactional
    public Map<String, Object> refundAuctionDeposits(Long auctionId) {
        List<AuctionEntryPass> activePasses = passRepository.findByAuctionIdAndStatus(auctionId, "ACTIVE");
        LocalDateTime now = LocalDateTime.now();
        BigDecimal totalRefunded = BigDecimal.ZERO;

        for (AuctionEntryPass pass : activePasses) {
            Wallet wallet = getOrCreateWallet(pass.getUserId());
            BigDecimal lockedRelease = pass.getDepositAmount().min(wallet.getLockedBalance());
            wallet.setLockedBalance(wallet.getLockedBalance().subtract(lockedRelease));
            wallet.setAvailableBalance(wallet.getAvailableBalance().add(pass.getDepositAmount()));
            wallet.setUpdatedAt(now);
            walletRepository.save(wallet);

            pass.setStatus("REFUNDED");
            pass.setUpdatedAt(now);
            passRepository.save(pass);

            totalRefunded = totalRefunded.add(pass.getDepositAmount());
        }

        return Map.of(
                "auctionId", auctionId,
                "refundedPasses", activePasses.size(),
                "totalRefunded", totalRefunded,
                "message", "Active 25% auction entry deposits refunded."
        );
    }

    private Wallet getOrCreateWallet(Long userId) {
        return walletRepository.findByUserId(userId)
                .orElseGet(() -> walletRepository.save(Wallet.builder()
                        .userId(userId)
                        .availableBalance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                        .lockedBalance(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                        .updatedAt(LocalDateTime.now())
                        .build()));
    }

    private Long requireAuthenticatedUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof PaymentPrincipal principal
                && principal.userId() != null) {
            return principal.userId();
        }
        throw new UnauthorizedException("Authenticated userId claim is required for wallet operations");
    }

    private WalletResponse toWalletResponse(Wallet wallet) {
        return WalletResponse.builder()
                .userId(wallet.getUserId())
                .availableBalance(wallet.getAvailableBalance())
                .lockedBalance(wallet.getLockedBalance())
                .auctionPasses(passRepository.findByUserId(wallet.getUserId()))
                .build();
    }
}
