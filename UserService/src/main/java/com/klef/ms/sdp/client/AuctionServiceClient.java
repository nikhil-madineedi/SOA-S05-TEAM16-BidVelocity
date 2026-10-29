package com.klef.ms.sdp.client;

import java.util.List;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

import com.klef.ms.sdp.dto.AuctionResponse;

@FeignClient(name = "auction-service", url = "${auction.service.url:}")
public interface AuctionServiceClient {

    @GetMapping("/auction/creator/{userId}")
    List<AuctionResponse> getAuctionsByCreator(
            @PathVariable("userId") Long userId,
            @RequestHeader(value = "Authorization", required = false) String token
    );
}
