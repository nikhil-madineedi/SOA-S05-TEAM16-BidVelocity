package com.klef.soa.ms.service;

import java.util.List;
import java.util.Map;

import com.klef.soa.ms.entity.Payment;

public interface PaymentService {

    Payment addPayment(Payment payment);

    Payment getPaymentById(Long paymentId);

    List<Payment> getAllPayments();

    List<Payment> getPaymentsByAuctionId(Long auctionId);

    List<Payment> getPaymentsByWinnerId(Long winnerId);

    Map<String, Object> verifyWinnerEligibility(Long auctionId);

    Payment updatePayment(Long paymentId, Payment payment);

    void deletePayment(Long paymentId);
}
