package com.klef.soa.ms.service;

import org.springframework.stereotype.Service;

import com.klef.soa.ms.client.BiddingServiceClient;
import com.klef.soa.ms.dto.BidResponse;
import com.klef.soa.ms.exception.ServiceUnavailableException;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class BiddingIntegrationService {

    private final BiddingServiceClient biddingServiceClient;

    @CircuitBreaker(name = "biddingServiceBreaker", fallbackMethod = "getHighestBidFallback")
    public BidResponse getHighestBidForAuction(Long auctionId, String token) {
        try {
            return biddingServiceClient.getHighestBid(auctionId, token);
        } catch (FeignException.NotFound ex) {
            throw new IllegalStateException(
                    "Cannot process payment: no bids found for auction " + auctionId);
        }
    }

    public BidResponse getHighestBidFallback(Long auctionId, String token, Throwable t) {
        if (t instanceof IllegalStateException ise) {
            throw ise;
        }
        log.warn("Circuit breaker fallback activated: BiddingService unavailable for auction {}: {}",
                auctionId, t != null ? t.getMessage() : "unknown error");
        throw new ServiceUnavailableException(
                "Bidding service is currently unavailable to verify the highest bidder for auction "
                        + auctionId + ". Circuit breaker fallback activated.");
    }
}
