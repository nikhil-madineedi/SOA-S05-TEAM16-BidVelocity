package com.klef.soa.ms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import com.klef.soa.ms.dto.BidResponse;
import com.klef.soa.ms.entity.Payment;
import com.klef.soa.ms.exception.ResourceNotFoundException;
import com.klef.soa.ms.repository.PaymentRepository;
import com.klef.soa.ms.service.AuctionClosingService;
import com.klef.soa.ms.service.BiddingIntegrationService;
import com.klef.soa.ms.service.PaymentServiceImpl;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplUnitTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private AuctionClosingService auctionClosingService;

    @Mock
    private BiddingIntegrationService biddingIntegrationService;

    @InjectMocks
    private PaymentServiceImpl paymentService;

    @Test
    @DisplayName("Unit: addPayment succeeds for highest bidder, assigns defaults, and triggers auction closing")
    void addPaymentDefaultsAndClosesAuction() {
        Payment input = Payment.builder()
                .auctionId(77L)
                .winnerId(12L)
                .amount(BigDecimal.valueOf(2200.50))
                .paymentMethod("UPI")
                .build();

        when(paymentRepository.findByAuctionId(77L)).thenReturn(Collections.emptyList());
        when(biddingIntegrationService.getHighestBidForAuction(eq(77L), any())).thenReturn(
                BidResponse.builder().bidId(10L).auctionId(77L).userId(12L).bidAmount(2200.50).build());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setPaymentId(1L);
            return p;
        });
        when(auctionClosingService.closeAuctionSafely(eq(77L), any())).thenReturn(true);

        Payment saved = paymentService.addPayment(input);

        assertThat(saved.getPaymentId()).isEqualTo(1L);
        assertThat(saved.getPaymentStatus()).isEqualTo("SUCCESS");
        assertThat(saved.getTransactionId()).startsWith("TXN-");
        assertThat(saved.getPaymentDate()).isNotNull();
        verify(auctionClosingService).closeAuctionSafely(eq(77L), any());
    }

    @Test
    @DisplayName("Unit: addPayment denies non-highest bidder and duplicate payments")
    void addPaymentDeniesNonHighestBidderAndDuplicates() {
        Payment input = Payment.builder()
                .auctionId(77L)
                .winnerId(99L)
                .amount(BigDecimal.valueOf(2200.50))
                .paymentMethod("UPI")
                .build();

        when(paymentRepository.findByAuctionId(77L)).thenReturn(Collections.emptyList());
        when(biddingIntegrationService.getHighestBidForAuction(eq(77L), any())).thenReturn(
                BidResponse.builder().bidId(10L).auctionId(77L).userId(12L).bidAmount(2500.0).build());

        assertThatThrownBy(() -> paymentService.addPayment(input))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Only the highest bidder");

        when(paymentRepository.findByAuctionId(77L)).thenReturn(List.of(
                Payment.builder().paymentId(5L).auctionId(77L).paymentStatus("SUCCESS").build()));

        assertThatThrownBy(() -> paymentService.addPayment(input))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("already been completed");
    }

    @Test
    @DisplayName("Unit: getPaymentById throws ResourceNotFoundException when missing")
    void getPaymentByIdMissing() {
        when(paymentRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.getPaymentById(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Payment not found");
    }
}
