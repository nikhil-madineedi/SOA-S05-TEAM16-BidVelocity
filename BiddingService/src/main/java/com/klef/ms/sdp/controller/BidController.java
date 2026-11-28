package com.klef.ms.sdp.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.klef.ms.sdp.dto.AuctionWithBidsResponse;
import com.klef.ms.sdp.dto.BidRequest;
import com.klef.ms.sdp.dto.BidResponse;
import com.klef.ms.sdp.service.BidService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Validated
@RequestMapping("/bid")
@CrossOrigin("*")
@RequiredArgsConstructor
public class BidController
{
    private final BidService bidService;

    @GetMapping("/")
    public String home()
    {
        return "Bidding Service Project";
    }

    @GetMapping("/test")
    public String test()
    {
        return "Bidding Service Controller is Working";
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @PostMapping("/add")
    public ResponseEntity<BidResponse> addBid(@Valid @RequestBody BidRequest bidRequest)
    {
        return new ResponseEntity<>(bidService.addBid(bidRequest), HttpStatus.CREATED);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/all")
    public ResponseEntity<List<BidResponse>> getAllBids()
    {
        return ResponseEntity.ok(bidService.getAllBids());
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/display/{bidId}")
    public ResponseEntity<BidResponse> getBidById(@PathVariable Long bidId)
    {
        return ResponseEntity.ok(bidService.getBidById(bidId));
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/displaybyauction/{auctionId}")
    public ResponseEntity<List<BidResponse>> getBidsByAuctionId(@PathVariable Long auctionId)
    {
        return ResponseEntity.ok(bidService.getBidsByAuctionId(auctionId));
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/highest/{auctionId}")
    public ResponseEntity<BidResponse> getHighestBid(@PathVariable Long auctionId)
    {
        return ResponseEntity.ok(bidService.getHighestBid(auctionId));
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/displaybyuser/{userId}")
    public ResponseEntity<List<BidResponse>> getBidsByUserId(@PathVariable Long userId)
    {
        return ResponseEntity.ok(bidService.getBidsByUserId(userId));
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/auction-with-bids/{auctionId}")
    public ResponseEntity<AuctionWithBidsResponse> getAuctionWithBids(
            @PathVariable Long auctionId,
            @RequestHeader(value = "Authorization", required = false) String authHeader)
    {
        return ResponseEntity.ok(bidService.getAuctionWithBids(auctionId, authHeader));
    }
}