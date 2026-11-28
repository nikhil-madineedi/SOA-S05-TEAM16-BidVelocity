package com.klef.soa.ms.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.klef.soa.ms.entity.AuctionEntryPass;

public interface AuctionEntryPassRepository extends JpaRepository<AuctionEntryPass, Long> {
    Optional<AuctionEntryPass> findByAuctionIdAndUserId(Long auctionId, Long userId);
    List<AuctionEntryPass> findByAuctionIdAndStatus(Long auctionId, String status);
    List<AuctionEntryPass> findByUserId(Long userId);
}
