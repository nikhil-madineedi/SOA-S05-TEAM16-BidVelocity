package com.klef.ms.sdp.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.klef.ms.sdp.entity.Bid;

public interface BidRepository extends JpaRepository<Bid, Long>
{
    List<Bid> findByAuctionId(Long auctionId);

    List<Bid> findByUserId(Long userId);

    List<Bid> findByAuctionIdOrderByBidAmountDesc(Long auctionId);
}