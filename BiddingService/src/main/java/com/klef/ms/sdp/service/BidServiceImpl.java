package com.klef.ms.sdp.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import com.klef.ms.sdp.dto.BidRequest;
import com.klef.ms.sdp.dto.BidResponse;
import com.klef.ms.sdp.entity.Bid;
import com.klef.ms.sdp.exception.ResourceNotFoundException;
import com.klef.ms.sdp.repository.BidRepository;

@Service
public class BidServiceImpl implements BidService
{
    @Autowired
    private BidRepository bidRepository;

    @Override
    public BidResponse addBid(BidRequest bidRequest)
    {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        Long userId = Long.valueOf(authentication.getName());

        Bid bid = new Bid();

        bid.setAuctionId(bidRequest.getAuctionId());
        bid.setUserId(userId);
        bid.setBidAmount(bidRequest.getBidAmount());
        bid.setBidTime(LocalDateTime.now());
        bid.setStatus("ACTIVE");

        Bid savedBid = bidRepository.save(bid);

        return convertToResponse(savedBid);
    }

    @Override
    public BidResponse getBidById(Long bidId)
    {
        Bid bid = bidRepository.findById(bidId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Bid not found"));

        return convertToResponse(bid);
    }

    @Override
    public List<BidResponse> getBidsByAuctionId(Long auctionId)
    {
        return bidRepository.findByAuctionId(auctionId)
                .stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());
    }

    @Override
    public BidResponse getHighestBid(Long auctionId)
    {
        Bid bid = bidRepository
                .findByAuctionIdOrderByBidAmountDesc(auctionId)
                .stream()
                .findFirst()
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "No bids found for this auction"));

        return convertToResponse(bid);
    }

    @Override
    public List<BidResponse> getBidsByUserId(Long userId)
    {
        return bidRepository.findByUserId(userId)
                .stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());
    }

    private BidResponse convertToResponse(Bid bid)
    {
        return new BidResponse(
                bid.getBidId(),
                bid.getAuctionId(),
                bid.getUserId(),
                bid.getBidAmount(),
                bid.getBidTime(),
                bid.getStatus()
        );
    }
}