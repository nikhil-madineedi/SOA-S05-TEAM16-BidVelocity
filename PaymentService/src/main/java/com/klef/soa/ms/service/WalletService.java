package com.klef.soa.ms.service;

import java.math.BigDecimal;
import java.util.Map;

import com.klef.soa.ms.dto.AuctionEntryRequest;
import com.klef.soa.ms.dto.AuctionEntryResponse;
import com.klef.soa.ms.dto.WalletResponse;

public interface WalletService {
    WalletResponse deposit(BigDecimal amount);
    WalletResponse getMyWallet();
    AuctionEntryResponse ensureAuctionEntryPass(AuctionEntryRequest request);
    void settleOnWinnerPayment(Long auctionId, Long winnerId);
    Map<String, Object> refundAuctionDeposits(Long auctionId);
}
