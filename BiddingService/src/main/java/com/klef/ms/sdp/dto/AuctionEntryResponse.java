package com.klef.ms.sdp.dto;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuctionEntryResponse {
    private Long id;
    private Long auctionId;
    private Long userId;
    private BigDecimal depositAmount;
    private String status;
    private BigDecimal availableBalance;
    private BigDecimal lockedBalance;
    private String message;
}
