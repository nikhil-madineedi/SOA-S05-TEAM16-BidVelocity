package com.klef.ms.sdp.dto;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuctionWithCreatorResponse {
    private Long id;
    private String itemName;
    private String description;
    private double startingPrice;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String status;
    private Long createdBy;
    private UserResponse creator;
    private String serviceStatus;
    private String message;
}
