package com.klef.ms.sdp.dto;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentResponse
{
    private Long paymentId;
    private Long auctionId;
    private Long bidId;
    private Long userId;
    private Double amount;
    private LocalDateTime paymentTime;
    private String status;
}
