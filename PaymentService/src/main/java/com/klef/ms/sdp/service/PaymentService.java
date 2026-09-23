package com.klef.ms.sdp.service;

import java.util.List;

import com.klef.ms.sdp.dto.PaymentRequest;
import com.klef.ms.sdp.dto.PaymentResponse;

public interface PaymentService
{
    PaymentResponse addPayment(PaymentRequest request);
    PaymentResponse getPaymentById(Long id);
    List<PaymentResponse> getAllPayments();
    List<PaymentResponse> getPaymentsByUser(Long userId);
    List<PaymentResponse> getPaymentsByAuction(Long auctionId);
    PaymentResponse createPaymentFromHighestBid(Long auctionId);
    PaymentResponse updatePaymentStatus(Long id, String status);
    void deletePayment(Long id);
}
