package com.klef.ms.sdp.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.klef.ms.sdp.dto.BidResponse;

@FeignClient(name = "BiddingService", configuration = com.klef.ms.sdp.configuration.FeignConfig.class)
public interface BiddingClient
{
    @GetMapping("/bid/highest/{auctionId}")
    BidResponse getHighestBid(@PathVariable Long auctionId);
}
