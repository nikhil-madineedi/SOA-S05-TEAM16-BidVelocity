package com.klef.soa.ms.dto;

import java.math.BigDecimal;
import java.util.List;

import com.klef.soa.ms.entity.AuctionEntryPass;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WalletResponse {
    private Long userId;
    private BigDecimal availableBalance;
    private BigDecimal lockedBalance;
    private List<AuctionEntryPass> auctionPasses;
}
