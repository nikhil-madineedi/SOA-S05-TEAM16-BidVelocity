package com.klef.soa.ms.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.klef.soa.ms.dto.BidResponse;
import com.klef.soa.ms.entity.Payment;
import com.klef.soa.ms.exception.ResourceNotFoundException;
import com.klef.soa.ms.repository.PaymentRepository;
import com.klef.soa.ms.security.PaymentPrincipal;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final AuctionClosingService auctionClosingService;
    private final BiddingIntegrationService biddingIntegrationService;
    private final WalletService walletService;

    @Override
    public Payment addPayment(Payment payment) {
        payment.setPaymentId(null);

        boolean alreadyPaid = paymentRepository.findByAuctionId(payment.getAuctionId())
                .stream()
                .anyMatch(existing -> "SUCCESS".equalsIgnoreCase(existing.getPaymentStatus()));
        if (alreadyPaid) {
            throw new IllegalStateException("Payment has already been completed for auction " + payment.getAuctionId());
        }

        String token = getCurrentAuthToken();
        BidResponse highestBid = validateHighestBidderAccess(payment.getAuctionId(), payment.getWinnerId(), token);
        payment.setWinnerId(highestBid.getUserId());

        if (payment.getPaymentDate() == null) {
            payment.setPaymentDate(LocalDateTime.now());
        }

        if (payment.getPaymentStatus() == null || payment.getPaymentStatus().isBlank()) {
            payment.setPaymentStatus("SUCCESS");
        }

        if (payment.getTransactionId() == null || payment.getTransactionId().isBlank()) {
            payment.setTransactionId("TXN-" + UUID.randomUUID());
        }

        Payment savedPayment = paymentRepository.save(payment);

        if ("SUCCESS".equalsIgnoreCase(savedPayment.getPaymentStatus()) && savedPayment.getAuctionId() != null) {
            walletService.settleOnWinnerPayment(savedPayment.getAuctionId(), savedPayment.getWinnerId());
            auctionClosingService.closeAuctionSafely(savedPayment.getAuctionId(), token);
        }

        return savedPayment;
    }

    @Override
    public Map<String, Object> verifyWinnerEligibility(Long auctionId) {
        String token = getCurrentAuthToken();
        BidResponse highestBid = validateHighestBidderAccess(auctionId, getAuthenticatedUserId(), token);
        return Map.of(
                "eligible", true,
                "auctionId", auctionId,
                "highestBidderId", highestBid.getUserId(),
                "highestBidAmount", highestBid.getBidAmount(),
                "message", "Authenticated user is the highest bidder and authorized to pay"
        );
    }

    private BidResponse validateHighestBidderAccess(Long auctionId, Long requestedWinnerId, String token) {
        BidResponse highestBid = biddingIntegrationService.getHighestBidForAuction(auctionId, token);
        if (highestBid == null || highestBid.getUserId() == null) {
            throw new IllegalStateException("Cannot process payment: no bids found for auction " + auctionId);
        }

        Long highestBidderId = highestBid.getUserId();
        Long authenticatedUserId = getAuthenticatedUserId();

        if (authenticatedUserId != null && !authenticatedUserId.equals(highestBidderId)) {
            throw new AccessDeniedException(
                    "Only the highest bidder (user ID: " + highestBidderId
                            + ") is authorized to access payment for auction " + auctionId);
        }

        if (requestedWinnerId != null && !requestedWinnerId.equals(highestBidderId)) {
            throw new AccessDeniedException(
                    "Only the highest bidder (user ID: " + highestBidderId
                            + ") is authorized to access payment for auction " + auctionId);
        }

        return highestBid;
    }

    private Long getAuthenticatedUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof PaymentPrincipal principal) {
            return principal.userId();
        }
        return null;
    }

    private boolean isAdminUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private String getCurrentAuthToken() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes != null && attributes.getRequest() != null) {
            return attributes.getRequest().getHeader("Authorization");
        }
        return null;
    }

    @Override
    public Payment getPaymentById(Long paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found with ID: " + paymentId));
    }

    @Override
    public List<Payment> getAllPayments() {
        return paymentRepository.findAll();
    }

    @Override
    public List<Payment> getPaymentsByAuctionId(Long auctionId) {
        return paymentRepository.findByAuctionId(auctionId);
    }

    @Override
    public List<Payment> getPaymentsByWinnerId(Long winnerId) {
        Long authenticatedUserId = getAuthenticatedUserId();
        if (authenticatedUserId != null && !isAdminUser() && !authenticatedUserId.equals(winnerId)) {
            throw new AccessDeniedException("You are only authorized to view your own payment records");
        }
        return paymentRepository.findByWinnerId(winnerId);
    }

    @Override
    public Payment updatePayment(Long paymentId, Payment payment) {
        Payment existing = getPaymentById(paymentId);

        existing.setAuctionId(payment.getAuctionId());
        existing.setWinnerId(payment.getWinnerId());
        existing.setAmount(payment.getAmount());
        existing.setPaymentStatus(payment.getPaymentStatus());
        existing.setPaymentMethod(payment.getPaymentMethod());
        existing.setPaymentDate(payment.getPaymentDate() != null
                ? payment.getPaymentDate()
                : existing.getPaymentDate());
        existing.setTransactionId(payment.getTransactionId());

        return paymentRepository.save(existing);
    }

    @Override
    public void deletePayment(Long paymentId) {
        Payment existing = getPaymentById(paymentId);
        paymentRepository.delete(existing);
    }
}
