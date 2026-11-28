package com.klef.ms.sdp.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.klef.ms.sdp.client.UserServiceClient;
import com.klef.ms.sdp.dto.AuctionRequest;
import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.dto.AuctionWithCreatorResponse;
import com.klef.ms.sdp.dto.UserResponse;
import com.klef.ms.sdp.entity.Auction;
import com.klef.ms.sdp.entity.AuctionStatus;
import com.klef.ms.sdp.exception.ResourceNotFoundException;
import com.klef.ms.sdp.repository.AuctionRepository;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuctionServiceImpl implements AuctionService 
{
    private final AuctionRepository repository;
    private final UserServiceClient userServiceClient;

    @Override
    public AuctionResponse saveAuction(AuctionRequest request) 
    {
        validateAuctionWindow(request);

        Auction auction = Auction.builder()
                .itemName(request.getItemName())
                .description(request.getDescription())
                .startingPrice(request.getStartingPrice())
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .createdBy(request.getCreatedBy())
                .status(AuctionStatus.CREATED)
                .build();

        Auction savedAuction = repository.save(auction);

        return mapToResponse(savedAuction);
    }

    @Override
    public List<AuctionResponse> getAllAuctions() 
    {
        return repository.findAll()
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Override
    public AuctionResponse getAuctionById(Long id) 
    {
        Auction auction = repository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Auction not found with id : " + id));

        return mapToResponse(auction);
    }

    @Override
    public AuctionResponse updateAuction(
            Long id,
            AuctionRequest request) 
    {
        validateAuctionWindow(request);

        Auction auction = repository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Auction not found with id : " + id));

        auction.setItemName(request.getItemName());
        auction.setDescription(request.getDescription());
        auction.setStartingPrice(request.getStartingPrice());
        auction.setStartTime(request.getStartTime());
        auction.setEndTime(request.getEndTime());
        auction.setCreatedBy(request.getCreatedBy());

        Auction updatedAuction = repository.save(auction);

        return mapToResponse(updatedAuction);
    }

    @Override
    public void deleteAuction(Long id) 
    {
        Auction auction = repository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Auction not found with id : " + id));

        repository.delete(auction);
    }

    @Override
    public AuctionResponse startAuction(Long id) 
    {
        Auction auction = repository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Auction not found with id : " + id));

        if (auction.getStatus() == AuctionStatus.CLOSED) {
            throw new IllegalStateException("Closed auction cannot be restarted");
        }

        auction.setStatus(AuctionStatus.ACTIVE);

        Auction updatedAuction = repository.save(auction);

        return mapToResponse(updatedAuction);
    }

    private void validateAuctionWindow(AuctionRequest request)
    {
        if (request.getStartTime() != null && request.getEndTime() != null
                && !request.getEndTime().isAfter(request.getStartTime()))
        {
            throw new IllegalArgumentException("End time must be after start time");
        }
    }

    @Override
    public AuctionResponse closeAuction(Long id) 
    {
        Auction auction = repository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Auction not found with id : " + id));

        auction.setStatus(AuctionStatus.CLOSED);

        Auction updatedAuction = repository.save(auction);

        return mapToResponse(updatedAuction);
    }

    @Override
    @CircuitBreaker(name = "userServiceBreaker", fallbackMethod = "getUserDetailsFallback")
    public AuctionWithCreatorResponse getAuctionWithCreator(Long id, String authHeader) 
    {
        Auction auction = repository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Auction not found with id : " + id));

        UserResponse creator = userServiceClient.getUserById(auction.getCreatedBy(), authHeader);

        return AuctionWithCreatorResponse.builder()
                .id(auction.getId())
                .itemName(auction.getItemName())
                .description(auction.getDescription())
                .startingPrice(auction.getStartingPrice())
                .startTime(auction.getStartTime())
                .endTime(auction.getEndTime())
                .status(auction.getStatus().name())
                .createdBy(auction.getCreatedBy())
                .creator(creator)
                .serviceStatus("USER_SERVICE_AVAILABLE")
                .message("Auction and creator details retrieved successfully.")
                .build();
    }

    public AuctionWithCreatorResponse getUserDetailsFallback(Long id, String authHeader, Throwable t) 
    {
        Auction auction = repository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Auction not found with id : " + id));

        UserResponse fallbackCreator = UserResponse.builder()
                .id(auction.getCreatedBy())
                .name("User Service Unavailable (Fallback)")
                .email("unavailable@system.local")
                .contact("N/A")
                .role("UNKNOWN")
                .build();

        return AuctionWithCreatorResponse.builder()
                .id(auction.getId())
                .itemName(auction.getItemName())
                .description(auction.getDescription())
                .startingPrice(auction.getStartingPrice())
                .startTime(auction.getStartTime())
                .endTime(auction.getEndTime())
                .status(auction.getStatus().name())
                .createdBy(auction.getCreatedBy())
                .creator(fallbackCreator)
                .serviceStatus("FALLBACK_USER_SERVICE_UNAVAILABLE")
                .message("User service is currently unavailable. Circuit breaker fallback activated: " + (t != null ? t.getMessage() : "Downstream unavailable"))
                .build();
    }

    @Override
    public List<AuctionResponse> getAuctionsByCreator(Long creatorId) 
    {
        return repository.findByCreatedBy(creatorId)
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    private AuctionResponse mapToResponse(Auction auction) 
    {
        return AuctionResponse.builder()
                .id(auction.getId())
                .itemName(auction.getItemName())
                .description(auction.getDescription())
                .startingPrice(auction.getStartingPrice())
                .startTime(auction.getStartTime())
                .endTime(auction.getEndTime())
                .status(auction.getStatus().name())
                .createdBy(auction.getCreatedBy())
                .build();
    }
}