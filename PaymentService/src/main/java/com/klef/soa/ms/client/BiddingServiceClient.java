package com.klef.soa.ms.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

import com.klef.soa.ms.dto.BidResponse;

@FeignClient(name = "bidding-service", url = "${bidding.service.url:}")
public interface BiddingServiceClient {

    @GetMapping("/bid/highest/{auctionId}")
    BidResponse getHighestBid(
            @PathVariable("auctionId") Long auctionId,
            @RequestHeader(value = "Authorization", required = false) String token
    );
}
