package com.klef.ms.sdp.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.klef.ms.sdp.entity.Payment;

public interface PaymentRepository extends JpaRepository<Payment, Long>
{
    List<Payment> findByUserId(Long userId);
    List<Payment> findByAuctionId(Long auctionId);
    boolean existsByBidId(Long bidId);
    java.util.Optional<Payment> findByBidId(Long bidId);
}
