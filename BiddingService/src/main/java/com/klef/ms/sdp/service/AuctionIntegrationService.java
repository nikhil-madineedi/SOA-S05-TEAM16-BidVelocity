package com.klef.ms.sdp.service;

import org.springframework.stereotype.Service;

import com.klef.ms.sdp.client.AuctionServiceClient;
import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.exception.ResourceNotFoundException;
import com.klef.ms.sdp.exception.ServiceUnavailableException;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuctionIntegrationService {

    private final AuctionServiceClient auctionServiceClient;

    @CircuitBreaker(name = "auctionServiceBreaker", fallbackMethod = "getAuctionForBiddingFallback")
    public AuctionResponse getAuctionForBidding(Long auctionId, String authHeader) {
        try {
            return auctionServiceClient.getAuctionById(auctionId, authHeader);
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Auction not found with id: " + auctionId);
        }
    }

    public AuctionResponse getAuctionForBiddingFallback(Long auctionId, String authHeader, Throwable t) {
        if (t instanceof ResourceNotFoundException rnfe) {
            throw rnfe;
        }
        log.warn("AuctionService unavailable while validating auction {}: {}",
                auctionId, t != null ? t.getMessage() : "unknown error");
        throw new ServiceUnavailableException(
                "Auction service is currently unavailable to validate auction " + auctionId
                        + ". Circuit breaker fallback activated.");
    }

    @CircuitBreaker(name = "auctionServiceBreaker", fallbackMethod = "getAuctionOptionalFallback")
    public AuctionResponse getAuctionOptional(Long auctionId, String authHeader) {
        try {
            return auctionServiceClient.getAuctionById(auctionId, authHeader);
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Auction not found with id: " + auctionId);
        }
    }

    public AuctionResponse getAuctionOptionalFallback(Long auctionId, String authHeader, Throwable t) {
        if (t instanceof ResourceNotFoundException rnfe) {
            throw rnfe;
        }
        log.warn("AuctionService unavailable while enriching bids for auction {}: {}",
                auctionId, t != null ? t.getMessage() : "unknown error");
        return null;
    }
}
