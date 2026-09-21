package com.klef.ms.sdp.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.klef.ms.sdp.dto.AuctionRequest;
import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.entity.Auction;
import com.klef.ms.sdp.entity.AuctionStatus;
import com.klef.ms.sdp.exception.ResourceNotFoundException;
import com.klef.ms.sdp.repository.AuctionRepository;

@Service
public class AuctionServiceImpl implements AuctionService 
{
    @Autowired
    private AuctionRepository repository;

    @Override
    public AuctionResponse saveAuction(AuctionRequest request) 
    {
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

        auction.setStatus(AuctionStatus.ACTIVE);

        Auction updatedAuction = repository.save(auction);

        return mapToResponse(updatedAuction);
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