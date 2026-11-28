package com.klef.ms.sdp.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.dto.AuctionWithBidsResponse;
import com.klef.ms.sdp.dto.BidRequest;
import com.klef.ms.sdp.dto.BidResponse;
import com.klef.ms.sdp.entity.Bid;
import com.klef.ms.sdp.exception.BidException;
import com.klef.ms.sdp.exception.ResourceNotFoundException;
import com.klef.ms.sdp.exception.UnauthorizedException;
import com.klef.ms.sdp.repository.BidRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BidServiceImpl implements BidService
{
    private final BidRepository bidRepository;
    private final AuctionIntegrationService auctionIntegrationService;
    private final PaymentIntegrationService paymentIntegrationService;

    @Override
    public BidResponse addBid(BidRequest bidRequest)
    {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || authentication.getPrincipal() == null) {
            throw new UnauthorizedException("User authentication with userId claim is required");
        }

        Long userId;
        try {
            userId = Long.valueOf(authentication.getName());
        } catch (NumberFormatException ex) {
            throw new UnauthorizedException("Invalid userId claim in token");
        }

        String authHeader = getCurrentAuthToken();
        AuctionResponse auction = auctionIntegrationService.getAuctionForBidding(
                bidRequest.getAuctionId(), authHeader);

        if (auction == null) {
            throw new ResourceNotFoundException("Auction not found with id: " + bidRequest.getAuctionId());
        }

        if (!"ACTIVE".equalsIgnoreCase(auction.getStatus())) {
            throw new BidException("Bidding is only allowed on ACTIVE auctions. Current status: " + auction.getStatus());
        }

        if (bidRequest.getBidAmount() < auction.getStartingPrice()) {
            throw new BidException("Bid amount must be at least the starting price: " + auction.getStartingPrice());
        }

        List<Bid> existingBids = bidRepository.findByAuctionIdOrderByBidAmountDesc(bidRequest.getAuctionId());
        if (!existingBids.isEmpty() && bidRequest.getBidAmount() <= existingBids.get(0).getBidAmount()) {
            throw new BidException("Bid amount must be higher than current highest bid: "
                    + existingBids.get(0).getBidAmount());
        }

        paymentIntegrationService.ensureAuctionEntryPass(
                bidRequest.getAuctionId(),
                BigDecimal.valueOf(auction.getStartingPrice()),
                authHeader);

        Bid bid = Bid.builder()
                .auctionId(bidRequest.getAuctionId())
                .userId(userId)
                .bidAmount(bidRequest.getBidAmount())
                .bidTime(LocalDateTime.now())
                .status("ACTIVE")
                .build();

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

    @Override
    public List<BidResponse> getAllBids()
    {
        return bidRepository.findAll()
                .stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());
    }

    @Override
    public AuctionWithBidsResponse getAuctionWithBids(Long auctionId, String authHeader)
    {
        String tokenToForward = (authHeader != null && !authHeader.isBlank()) ? authHeader : getCurrentAuthToken();
        AuctionResponse auction = auctionIntegrationService.getAuctionOptional(auctionId, tokenToForward);

        List<BidResponse> bids = bidRepository.findByAuctionIdOrderByBidAmountDesc(auctionId)
                .stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());

        Double highest = bids.isEmpty() ? null : bids.get(0).getBidAmount();

        if (auction == null) {
            return AuctionWithBidsResponse.builder()
                    .auctionId(auctionId)
                    .auction(AuctionResponse.builder()
                            .id(auctionId)
                            .itemName("Auction Service Unavailable (Fallback)")
                            .status("UNKNOWN")
                            .build())
                    .bids(bids)
                    .highestBidAmount(highest)
                    .serviceStatus("FALLBACK_AUCTION_SERVICE_UNAVAILABLE")
                    .message("Auction service is currently unavailable. Returning local bid history via circuit breaker fallback.")
                    .build();
        }

        return AuctionWithBidsResponse.builder()
                .auctionId(auctionId)
                .auction(auction)
                .bids(bids)
                .highestBidAmount(highest)
                .serviceStatus("AUCTION_SERVICE_AVAILABLE")
                .message("Auction details and bid history retrieved successfully.")
                .build();
    }

    private String getCurrentAuthToken()
    {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes != null && attributes.getRequest() != null) {
            return attributes.getRequest().getHeader("Authorization");
        }
        return null;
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