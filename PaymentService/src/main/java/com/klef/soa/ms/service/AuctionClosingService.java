package com.klef.soa.ms.service;

import org.springframework.stereotype.Service;

import com.klef.soa.ms.client.AuctionServiceClient;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuctionClosingService {

    private final AuctionServiceClient auctionServiceClient;

    @CircuitBreaker(name = "auctionServiceBreaker", fallbackMethod = "closeAuctionFallback")
    public boolean closeAuctionSafely(Long auctionId, String token) {
        auctionServiceClient.closeAuction(auctionId, token);
        log.info("Auction {} was successfully closed after payment completion.", auctionId);
        return true;
    }

    public boolean closeAuctionFallback(Long auctionId, String token, Throwable t) {
        log.warn("Circuit breaker fallback activated: Payment saved, but AuctionService unavailable to close auction {}: {}",
                auctionId, t != null ? t.getMessage() : "unknown error");
        return false;
    }
}
