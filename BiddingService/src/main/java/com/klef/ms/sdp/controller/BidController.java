package com.klef.ms.sdp.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.klef.ms.sdp.dto.BidRequest;
import com.klef.ms.sdp.dto.BidResponse;
import com.klef.ms.sdp.service.BidService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/bid")
public class BidController
{
    @Autowired
    private BidService bidService;

    @GetMapping("/test")
    public String test()
    {
        return "Bidding Service Controller is Working";
    }

    @PostMapping("/add")
    public ResponseEntity<BidResponse> addBid(@Valid @RequestBody BidRequest bidRequest)
    {
        return ResponseEntity.ok(bidService.addBid(bidRequest));
    }

    @GetMapping("/display/{bidId}")
    public ResponseEntity<BidResponse> getBidById(@PathVariable Long bidId)
    {
        return ResponseEntity.ok(bidService.getBidById(bidId));
    }

    @GetMapping("/displaybyauction/{auctionId}")
    public ResponseEntity<List<BidResponse>> getBidsByAuctionId(@PathVariable Long auctionId)
    {
        return ResponseEntity.ok(bidService.getBidsByAuctionId(auctionId));
    }

    @GetMapping("/highest/{auctionId}")
    public ResponseEntity<BidResponse> getHighestBid(@PathVariable Long auctionId)
    {
        return ResponseEntity.ok(bidService.getHighestBid(auctionId));
    }

    @GetMapping("/displaybyuser/{userId}")
    public ResponseEntity<List<BidResponse>> getBidsByUserId(@PathVariable Long userId)
    {
        return ResponseEntity.ok(bidService.getBidsByUserId(userId));
    }
}