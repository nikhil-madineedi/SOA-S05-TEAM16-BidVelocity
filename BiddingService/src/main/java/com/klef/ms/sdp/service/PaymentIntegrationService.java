package com.klef.ms.sdp.service;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.klef.ms.sdp.client.PaymentServiceClient;
import com.klef.ms.sdp.dto.AuctionEntryRequest;
import com.klef.ms.sdp.dto.AuctionEntryResponse;
import com.klef.ms.sdp.exception.BidException;
import com.klef.ms.sdp.exception.ServiceUnavailableException;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentIntegrationService {

    private final PaymentServiceClient paymentServiceClient;
    private final ObjectMapper objectMapper;

    @CircuitBreaker(name = "paymentServiceBreaker", fallbackMethod = "ensureEntryPassFallback")
    public AuctionEntryResponse ensureAuctionEntryPass(Long auctionId, BigDecimal startingPrice, String authHeader) {
        try {
            return paymentServiceClient.ensureAuctionEntryPass(
                    AuctionEntryRequest.builder()
                            .auctionId(auctionId)
                            .startingPrice(startingPrice)
                            .build(),
                    authHeader
            );
        } catch (FeignException.BadRequest ex) {
            throw new BidException(extractErrorMessage(ex,
                    "Insufficient wallet balance for 25% auction entry deposit."));
        }
    }

    public AuctionEntryResponse ensureEntryPassFallback(
            Long auctionId, BigDecimal startingPrice, String authHeader, Throwable t) {
        if (t instanceof BidException be) {
            throw be;
        }
        log.warn("PaymentService unavailable while locking 25% entry deposit for auction {}: {}",
                auctionId, t != null ? t.getMessage() : "unknown error");
        throw new ServiceUnavailableException(
                "Payment service is currently unavailable to verify 25% auction entry deposit for auction "
                        + auctionId + ". Circuit breaker fallback activated.");
    }

    private String extractErrorMessage(FeignException ex, String defaultMessage) {
        try {
            String body = ex.contentUTF8();
            if (body != null && !body.isBlank()) {
                JsonNode node = objectMapper.readTree(body);
                if (node.hasNonNull("message")) {
                    return node.get("message").asText();
                }
            }
        } catch (Exception ignored) {
        }
        return defaultMessage;
    }
}
