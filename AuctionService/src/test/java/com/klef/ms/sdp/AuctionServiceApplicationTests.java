package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.klef.ms.sdp.dto.AuctionWithCreatorResponse;
import com.klef.ms.sdp.entity.Auction;
import com.klef.ms.sdp.entity.AuctionStatus;
import com.klef.ms.sdp.repository.AuctionRepository;
import com.klef.ms.sdp.service.AuctionService;

@SpringBootTest
@Transactional
class AuctionServiceApplicationTests {

    @Autowired
    private AuctionService auctionService;

    @Autowired
    private AuctionRepository auctionRepository;

    @Test
    void contextLoads() {
    }

    @Test
    @DisplayName("Requirement 5: Circuit Breaker Fallback activates when UserService is unavailable")
    void testCircuitBreakerFallbackWhenUserServiceUnavailable() {
        // Given an existing auction created by user ID 99
        Auction auction = auctionRepository.save(Auction.builder()
                .itemName("Antique Pocket Watch")
                .description("Vintage 1920s gold pocket watch")
                .startingPrice(1200.0)
                .startTime(LocalDateTime.now())
                .endTime(LocalDateTime.now().plusDays(3))
                .status(AuctionStatus.CREATED)
                .createdBy(99L)
                .build());

        // When fetching auction details with creator while UserService is offline
        AuctionWithCreatorResponse response = 
                auctionService.getAuctionWithCreator(auction.getId(), null);

        // Then circuit breaker fallback responds gracefully without crashing
        assertThat(response).isNotNull();
        assertThat(response.getId()).isEqualTo(auction.getId());
        assertThat(response.getItemName()).isEqualTo("Antique Pocket Watch");
        assertThat(response.getCreatedBy()).isEqualTo(99L);
        assertThat(response.getServiceStatus()).isEqualTo("FALLBACK_USER_SERVICE_UNAVAILABLE");
        assertThat(response.getCreator()).isNotNull();
        assertThat(response.getCreator().getId()).isEqualTo(99L);
        assertThat(response.getCreator().getName()).contains("User Service Unavailable");
    }

}
