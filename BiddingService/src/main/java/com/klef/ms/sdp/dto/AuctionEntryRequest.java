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
public class AuctionEntryRequest {
    private Long auctionId;
    private BigDecimal startingPrice;
}
