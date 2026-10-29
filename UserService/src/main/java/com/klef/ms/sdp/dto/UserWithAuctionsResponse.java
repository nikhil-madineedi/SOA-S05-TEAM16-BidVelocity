package com.klef.ms.sdp.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserWithAuctionsResponse {
    private Long userId;
    private String name;
    private String email;
    private String contact;
    private String role;
    private List<AuctionResponse> auctions;
    private String serviceStatus;
    private String message;
}
