package com.klef.ms.sdp.service;

import java.util.List;

import com.klef.ms.sdp.dto.AuctionRequest;
import com.klef.ms.sdp.dto.AuctionResponse;

public interface AuctionService 
{

    AuctionResponse saveAuction(AuctionRequest request);

    List<AuctionResponse> getAllAuctions();

    AuctionResponse getAuctionById(Long id);

    AuctionResponse updateAuction(Long id, AuctionRequest request);

    void deleteAuction(Long id);

    AuctionResponse startAuction(Long id);

    AuctionResponse closeAuction(Long id);

}