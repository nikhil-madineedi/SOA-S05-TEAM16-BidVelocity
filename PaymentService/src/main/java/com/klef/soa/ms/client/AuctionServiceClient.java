package com.klef.soa.ms.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "auction-service", url = "${auction.service.url:}")
public interface AuctionServiceClient {

    @PutMapping("/auction/close/{id}")
    void closeAuction(
            @PathVariable("id") Long id,
            @RequestHeader(value = "Authorization", required = false) String token
    );
}
