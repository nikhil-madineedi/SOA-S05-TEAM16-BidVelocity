package com.klef.ms.sdp.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.klef.ms.sdp.dto.AuctionRequest;
import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.dto.AuctionWithCreatorResponse;
import com.klef.ms.sdp.service.AuctionService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Validated
@RequestMapping("/auction")
@CrossOrigin("*")
@RequiredArgsConstructor
public class AuctionController 
{
    private final AuctionService service;

    @GetMapping("/")
    public String home() 
    {
        return "Auction Service Project";
    }

    @GetMapping("/test")
    public String test() 
    {
        return "Test API Call";
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @PostMapping("/add")
    public ResponseEntity<AuctionResponse> saveAuction(
            @Valid @RequestBody AuctionRequest request) 
    {
        return new ResponseEntity<>(
                service.saveAuction(request),
                HttpStatus.CREATED);
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/displayall")
    public ResponseEntity<List<AuctionResponse>> getAllAuctions() 
    {
        return ResponseEntity.ok(
                service.getAllAuctions());
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/display/{id}")
    public ResponseEntity<AuctionResponse> getAuctionById(
            @PathVariable Long id) 
    {
        return ResponseEntity.ok(
                service.getAuctionById(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping({"/display-with-creator/{id}", "/{id}/details-with-creator"})
    public ResponseEntity<AuctionWithCreatorResponse> getAuctionWithCreator(
            @PathVariable Long id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) 
    {
        return ResponseEntity.ok(
                service.getAuctionWithCreator(id, authHeader));
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("/creator/{userId}")
    public ResponseEntity<List<AuctionResponse>> getAuctionsByCreator(
            @PathVariable Long userId) 
    {
        return ResponseEntity.ok(
                service.getAuctionsByCreator(userId));
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @PutMapping("/update/{id}")
    public ResponseEntity<AuctionResponse> updateAuction(
            @PathVariable Long id,
            @Valid @RequestBody AuctionRequest request) 
    {
        return ResponseEntity.ok(
                service.updateAuction(id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/delete/{id}")
    public ResponseEntity<String> deleteAuction(
            @PathVariable Long id) 
    {
        service.deleteAuction(id);

        return ResponseEntity.ok(
                "Auction deleted successfully.");
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @PutMapping("/start/{id}")
    public ResponseEntity<AuctionResponse> startAuction(
            @PathVariable Long id) 
    {
        return ResponseEntity.ok(
                service.startAuction(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @PutMapping("/close/{id}")
    public ResponseEntity<AuctionResponse> closeAuction(
            @PathVariable Long id) 
    {
        return ResponseEntity.ok(
                service.closeAuction(id));
    }
}