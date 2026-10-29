package com.klef.soa.ms.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.klef.soa.ms.client.AuctionServiceClient;
import com.klef.soa.ms.entity.Payment;
import com.klef.soa.ms.repository.PaymentRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentServiceImpl implements PaymentService {

    private final PaymentRepository paymentRepository;
    private final AuctionServiceClient auctionServiceClient;

    @Override
    public Payment addPayment(Payment payment) {
        payment.setPaymentId(null);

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

        // When payment is SUCCESS and auctionId is provided, automatically close the auction
        if ("SUCCESS".equalsIgnoreCase(savedPayment.getPaymentStatus()) && savedPayment.getAuctionId() != null) {
            try {
                String token = getCurrentAuthToken();
                auctionServiceClient.closeAuction(savedPayment.getAuctionId(), token);
                log.info("Auction {} was successfully closed after payment completion.", savedPayment.getAuctionId());
            } catch (Exception e) {
                log.warn("Notice: Payment {} was saved, but could not close auction {} automatically: {}",
                        savedPayment.getPaymentId(), savedPayment.getAuctionId(), e.getMessage());
            }
        }

        return savedPayment;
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
                .orElseThrow(() -> new RuntimeException("Payment not found with ID: " + paymentId));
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
