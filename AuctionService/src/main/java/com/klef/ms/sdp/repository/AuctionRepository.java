package com.klef.ms.sdp.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.klef.ms.sdp.entity.Auction;

@Repository
public interface AuctionRepository extends JpaRepository<Auction, Long> 
{
    List<Auction> findByCreatedBy(Long createdBy);
}