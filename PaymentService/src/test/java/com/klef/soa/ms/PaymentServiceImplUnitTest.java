package com.klef.soa.ms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.klef.soa.ms.entity.Payment;
import com.klef.soa.ms.exception.ResourceNotFoundException;
import com.klef.soa.ms.repository.PaymentRepository;
import com.klef.soa.ms.service.AuctionClosingService;
import com.klef.soa.ms.service.PaymentServiceImpl;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplUnitTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private AuctionClosingService auctionClosingService;

    @InjectMocks
    private PaymentServiceImpl paymentService;

    @Test
    @DisplayName("Unit: addPayment assigns default SUCCESS status, transactionId, and triggers auction closing")
    void addPaymentDefaultsAndClosesAuction() {
        Payment input = Payment.builder()
                .auctionId(77L)
                .winnerId(12L)
                .amount(BigDecimal.valueOf(2200.50))
                .paymentMethod("UPI")
                .build();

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
    @DisplayName("Unit: getPaymentById throws ResourceNotFoundException when missing")
    void getPaymentByIdMissing() {
        when(paymentRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> paymentService.getPaymentById(999L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Payment not found");
    }
}
