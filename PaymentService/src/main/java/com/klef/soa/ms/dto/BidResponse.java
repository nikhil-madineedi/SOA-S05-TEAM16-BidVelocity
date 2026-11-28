package com.klef.soa.ms.dto;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BidResponse {
    private Long bidId;
    private Long auctionId;
    private Long userId;
    private Double bidAmount;
    private LocalDateTime bidTime;
    private String status;
}
