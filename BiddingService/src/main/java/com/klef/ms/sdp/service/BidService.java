package com.klef.ms.sdp.service;

import java.util.List;

import com.klef.ms.sdp.dto.BidRequest;
import com.klef.ms.sdp.dto.BidResponse;

public interface BidService
{
    BidResponse addBid(BidRequest bidRequest);

    BidResponse getBidById(Long bidId);

    List<BidResponse> getBidsByAuctionId(Long auctionId);

    BidResponse getHighestBid(Long auctionId);

    List<BidResponse> getBidsByUserId(Long userId);
}