package com.klef.ms.sdp.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuctionWithBidsResponse {
    private Long auctionId;
    private AuctionResponse auction;
    private List<BidResponse> bids;
    private Double highestBidAmount;
    private String serviceStatus;
    private String message;
}
