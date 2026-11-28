package com.klef.ms.sdp.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import com.klef.ms.sdp.dto.AuctionEntryRequest;
import com.klef.ms.sdp.dto.AuctionEntryResponse;

@FeignClient(name = "payment-service", url = "${payment.service.url:}")
public interface PaymentServiceClient {

    @PostMapping("/wallet/enter")
    AuctionEntryResponse ensureAuctionEntryPass(
            @RequestBody AuctionEntryRequest request,
            @RequestHeader(value = "Authorization", required = false) String token
    );
}
