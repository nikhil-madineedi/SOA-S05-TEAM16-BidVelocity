package com.klef.ms.sdp.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "bids")
@Getter
@Setter
@ToString
@EqualsAndHashCode(of = "bidId")
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Bid
{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long bidId;

    private Long auctionId;

    private Long userId;

    private Double bidAmount;

    private LocalDateTime bidTime;

    private String status;
}