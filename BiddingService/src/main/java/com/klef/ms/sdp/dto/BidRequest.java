package com.klef.ms.sdp.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BidRequest
{
    @NotNull
    private Long auctionId;

    @NotNull
    @Positive
    private Double bidAmount;
}