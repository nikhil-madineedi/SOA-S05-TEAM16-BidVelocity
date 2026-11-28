package com.klef.soa.ms;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.klef.soa.ms.client.AuctionServiceClient;
import com.klef.soa.ms.client.BiddingServiceClient;
import com.klef.soa.ms.dto.BidResponse;
import com.klef.soa.ms.entity.Payment;
import com.klef.soa.ms.service.PaymentService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;

@SpringBootTest
class PaymentServiceApplicationTests {

    @MockitoBean
    private AuctionServiceClient auctionServiceClient;

    @MockitoBean
    private BiddingServiceClient biddingServiceClient;

    @Autowired
    private PaymentService paymentService;

    @Test
    void contextLoads() {
    }

    @Test
    void testAddPayment_AutomaticallyClosesAuction() {
        Mockito.when(biddingServiceClient.getHighestBid(eq(101L), any()))
                .thenReturn(BidResponse.builder()
                        .bidId(1L)
                        .auctionId(101L)
                        .userId(5L)
                        .bidAmount(1500.0)
                        .status("ACTIVE")
                        .build());

        Payment payment = new Payment();
        payment.setAuctionId(101L);
        payment.setWinnerId(5L);
        payment.setAmount(java.math.BigDecimal.valueOf(1500.00));
        payment.setPaymentMethod("CREDIT_CARD");

        Payment saved = paymentService.addPayment(payment);

        assertNotNull(saved.getPaymentId());
        assertEquals("SUCCESS", saved.getPaymentStatus());
        assertNotNull(saved.getTransactionId());

        // Verify AuctionServiceClient was called to close the auction
        Mockito.verify(auctionServiceClient, Mockito.times(1)).closeAuction(eq(101L), any());
    }
}
