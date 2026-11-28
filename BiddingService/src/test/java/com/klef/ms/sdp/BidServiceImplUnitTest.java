package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.dto.AuctionWithBidsResponse;
import com.klef.ms.sdp.dto.BidRequest;
import com.klef.ms.sdp.dto.BidResponse;
import com.klef.ms.sdp.entity.Bid;
import com.klef.ms.sdp.exception.BidException;
import com.klef.ms.sdp.repository.BidRepository;
import com.klef.ms.sdp.service.AuctionIntegrationService;
import com.klef.ms.sdp.service.BidServiceImpl;

@ExtendWith(MockitoExtension.class)
class BidServiceImplUnitTest {

    @Mock
    private BidRepository bidRepository;

    @Mock
    private AuctionIntegrationService auctionIntegrationService;

    @InjectMocks
    private BidServiceImpl bidService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(15L, null, Collections.emptyList()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Unit: addBid succeeds when auction is ACTIVE and bid beats starting price & highest bid")
    void addBidSuccess() {
        AuctionResponse activeAuction = AuctionResponse.builder()
                .id(10L)
                .itemName("Watch")
                .startingPrice(500.0)
                .status("ACTIVE")
                .build();

        when(auctionIntegrationService.getAuctionForBidding(eq(10L), any())).thenReturn(activeAuction);
        when(bidRepository.findByAuctionIdOrderByBidAmountDesc(10L)).thenReturn(Collections.emptyList());
        when(bidRepository.save(any(Bid.class))).thenAnswer(inv -> {
            Bid b = inv.getArgument(0);
            b.setBidId(1L);
            return b;
        });

        BidResponse res = bidService.addBid(new BidRequest(10L, 650.0));
        assertThat(res.getBidId()).isEqualTo(1L);
        assertThat(res.getUserId()).isEqualTo(15L);
        assertThat(res.getBidAmount()).isEqualTo(650.0);
    }

    @Test
    @DisplayName("Unit: addBid rejects bid when auction is CLOSED or below highest bid")
    void addBidRejectsClosedAuctionAndLowBid() {
        AuctionResponse closed = AuctionResponse.builder()
                .id(10L)
                .startingPrice(500.0)
                .status("CLOSED")
                .build();
        when(auctionIntegrationService.getAuctionForBidding(eq(10L), any())).thenReturn(closed);

        assertThatThrownBy(() -> bidService.addBid(new BidRequest(10L, 700.0)))
                .isInstanceOf(BidException.class)
                .hasMessageContaining("ACTIVE");

        AuctionResponse active = AuctionResponse.builder()
                .id(10L)
                .startingPrice(500.0)
                .status("ACTIVE")
                .build();
        Bid existingHighest = Bid.builder().bidId(2L).auctionId(10L).userId(9L).bidAmount(900.0).build();
        when(auctionIntegrationService.getAuctionForBidding(eq(10L), any())).thenReturn(active);
        when(bidRepository.findByAuctionIdOrderByBidAmountDesc(10L)).thenReturn(List.of(existingHighest));

        assertThatThrownBy(() -> bidService.addBid(new BidRequest(10L, 850.0)))
                .isInstanceOf(BidException.class)
                .hasMessageContaining("higher than current highest bid");
    }

    @Test
    @DisplayName("Unit: getAuctionWithBids handles fallback gracefully when AuctionService is down")
    void getAuctionWithBidsFallback() {
        Bid bid = Bid.builder()
                .bidId(1L)
                .auctionId(10L)
                .userId(15L)
                .bidAmount(1100.0)
                .bidTime(LocalDateTime.now())
                .status("ACTIVE")
                .build();

        when(auctionIntegrationService.getAuctionOptional(eq(10L), any())).thenReturn(null);
        when(bidRepository.findByAuctionIdOrderByBidAmountDesc(10L)).thenReturn(List.of(bid));

        AuctionWithBidsResponse res = bidService.getAuctionWithBids(10L, null);
        assertThat(res.getServiceStatus()).isEqualTo("FALLBACK_AUCTION_SERVICE_UNAVAILABLE");
        assertThat(res.getHighestBidAmount()).isEqualTo(1100.0);
        assertThat(res.getBids()).hasSize(1);
    }
}
