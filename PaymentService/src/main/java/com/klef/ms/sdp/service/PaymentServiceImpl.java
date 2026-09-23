package com.klef.ms.sdp.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.klef.ms.sdp.client.BiddingClient;
import com.klef.ms.sdp.client.UserClient;
import com.klef.ms.sdp.dto.BidResponse;
import com.klef.ms.sdp.dto.PaymentRequest;
import com.klef.ms.sdp.dto.PaymentResponse;
import com.klef.ms.sdp.dto.UserResponse;
import com.klef.ms.sdp.entity.Payment;
import com.klef.ms.sdp.entity.PaymentStatus;
import com.klef.ms.sdp.exception.ResourceNotFoundException;
import com.klef.ms.sdp.repository.PaymentRepository;

@Service
public class PaymentServiceImpl implements PaymentService
{
    @Autowired
    private PaymentRepository repository;
    @Autowired
    private UserClient userClient;
    @Autowired
    private BiddingClient biddingClient;

    @Override
    @Transactional
    public PaymentResponse addPayment(PaymentRequest request)
    {
        Long userId = currentUserId();
        UserResponse user = userClient.getUserById(userId);
        if (user == null || user.getId() == null)
        {
            throw new ResourceNotFoundException("User not found with id : " + userId);
        }
        if (repository.existsByBidId(request.getBidId()))
        {
            throw new IllegalArgumentException("Payment already exists for bid id : " + request.getBidId());
        }
        Payment payment = Payment.builder()
                .auctionId(request.getAuctionId())
                .bidId(request.getBidId())
                .userId(userId)
                .amount(request.getAmount())
                .paymentTime(LocalDateTime.now())
                .status(PaymentStatus.PENDING)
                .build();
        return map(repository.save(payment));
    }

    @Override
    public PaymentResponse createPaymentFromHighestBid(Long auctionId)
    {
        BidResponse bid = biddingClient.getHighestBid(auctionId);
        if (bid == null || bid.getUserId() == null)
        {
            throw new ResourceNotFoundException("No winning bid found for auction id : " + auctionId);
        }
        UserResponse user = userClient.getUserById(bid.getUserId());
        if (user == null || user.getId() == null)
        {
            throw new ResourceNotFoundException("User not found with id : " + bid.getUserId());
        }
        if (repository.existsByBidId(bid.getBidId()))
        {
            return map(repository.findByBidId(bid.getBidId()).get());
        }
        Payment payment = Payment.builder()
                .auctionId(auctionId)
                .bidId(bid.getBidId())
                .userId(bid.getUserId())
                .amount(bid.getBidAmount())
                .paymentTime(LocalDateTime.now())
                .status(PaymentStatus.PENDING)
                .build();
        return map(repository.save(payment));
    }

    @Override
    public PaymentResponse getPaymentById(Long id)
    {
        return map(repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Payment not found with id : " + id)));
    }

    @Override
    public List<PaymentResponse> getAllPayments()
    {
        return repository.findAll().stream().map(this::map).collect(Collectors.toList());
    }

    @Override
    public List<PaymentResponse> getPaymentsByUser(Long userId)
    {
        return repository.findByUserId(userId).stream().map(this::map).collect(Collectors.toList());
    }

    @Override
    public List<PaymentResponse> getPaymentsByAuction(Long auctionId)
    {
        return repository.findByAuctionId(auctionId).stream().map(this::map).collect(Collectors.toList());
    }

    @Override
    @Transactional
    public PaymentResponse updatePaymentStatus(Long id, String status)
    {
        Payment payment = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Payment not found with id : " + id));
        payment.setStatus(PaymentStatus.valueOf(status.toUpperCase()));
        return map(repository.save(payment));
    }

    @Override
    @Transactional
    public void deletePayment(Long id)
    {
        Payment payment = repository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Payment not found with id : " + id));
        repository.delete(payment);
    }

    private Long currentUserId()
    {
        String value = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getName();
        return Long.valueOf(value);
    }

    private PaymentResponse map(Payment p)
    {
        return new PaymentResponse(p.getPaymentId(), p.getAuctionId(), p.getBidId(), p.getUserId(), p.getAmount(), p.getPaymentTime(), p.getStatus().name());
    }
}
