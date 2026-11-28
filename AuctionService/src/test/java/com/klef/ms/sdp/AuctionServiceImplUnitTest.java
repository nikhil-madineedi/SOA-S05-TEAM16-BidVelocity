package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.klef.ms.sdp.client.UserServiceClient;
import com.klef.ms.sdp.dto.AuctionRequest;
import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.dto.AuctionWithCreatorResponse;
import com.klef.ms.sdp.dto.UserResponse;
import com.klef.ms.sdp.entity.Auction;
import com.klef.ms.sdp.entity.AuctionStatus;
import com.klef.ms.sdp.exception.ResourceNotFoundException;
import com.klef.ms.sdp.repository.AuctionRepository;
import com.klef.ms.sdp.service.AuctionServiceImpl;

@ExtendWith(MockitoExtension.class)
class AuctionServiceImplUnitTest {

    @Mock
    private AuctionRepository repository;

    @Mock
    private UserServiceClient userServiceClient;

    @InjectMocks
    private AuctionServiceImpl auctionService;

    @Test
    @DisplayName("Unit: saveAuction validates endTime > startTime and sets CREATED status")
    void saveAuctionValidatesWindowAndSetsCreated() {
        LocalDateTime now = LocalDateTime.now();
        AuctionRequest invalidReq = AuctionRequest.builder()
                .itemName("Watch")
                .description("Gold")
                .startingPrice(500.0)
                .startTime(now.plusHours(2))
                .endTime(now.plusHours(1))
                .createdBy(1L)
                .build();

        assertThatThrownBy(() -> auctionService.saveAuction(invalidReq))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("End time must be after start time");

        AuctionRequest validReq = AuctionRequest.builder()
                .itemName("Watch")
                .description("Gold")
                .startingPrice(500.0)
                .startTime(now)
                .endTime(now.plusHours(5))
                .createdBy(1L)
                .build();

        when(repository.save(any(Auction.class))).thenAnswer(inv -> {
            Auction a = inv.getArgument(0);
            a.setId(12L);
            return a;
        });

        AuctionResponse res = auctionService.saveAuction(validReq);
        assertThat(res.getId()).isEqualTo(12L);
        assertThat(res.getStatus()).isEqualTo("CREATED");
    }

    @Test
    @DisplayName("Unit: startAuction rejects restarting a CLOSED auction")
    void startClosedAuctionThrowsIllegalState() {
        Auction closed = Auction.builder()
                .id(3L)
                .itemName("Item")
                .description("Desc")
                .startingPrice(100.0)
                .startTime(LocalDateTime.now())
                .endTime(LocalDateTime.now().plusDays(1))
                .status(AuctionStatus.CLOSED)
                .createdBy(1L)
                .build();

        when(repository.findById(3L)).thenReturn(Optional.of(closed));

        assertThatThrownBy(() -> auctionService.startAuction(3L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Closed auction cannot be restarted");
    }

    @Test
    @DisplayName("Unit: getAuctionById throws ResourceNotFoundException when missing")
    void getAuctionByIdMissing() {
        when(repository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> auctionService.getAuctionById(404L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Unit: getAuctionWithCreator enriches creator and fallback handles offline UserService")
    void getAuctionWithCreatorAndFallback() {
        Auction auction = Auction.builder()
                .id(8L)
                .itemName("Laptop")
                .description("Pro")
                .startingPrice(800.0)
                .startTime(LocalDateTime.now())
                .endTime(LocalDateTime.now().plusDays(1))
                .status(AuctionStatus.ACTIVE)
                .createdBy(5L)
                .build();

        UserResponse creator = UserResponse.builder()
                .id(5L)
                .name("Alice")
                .email("alice@example.com")
                .contact("9876543210")
                .role("CUSTOMER")
                .build();

        when(repository.findById(8L)).thenReturn(Optional.of(auction));
        when(userServiceClient.getUserById(5L, "Bearer tok")).thenReturn(creator);

        AuctionWithCreatorResponse normal = auctionService.getAuctionWithCreator(8L, "Bearer tok");
        assertThat(normal.getServiceStatus()).isEqualTo("USER_SERVICE_AVAILABLE");
        assertThat(normal.getCreator().getName()).isEqualTo("Alice");

        AuctionWithCreatorResponse fallback = auctionService.getUserDetailsFallback(
                8L, "Bearer tok", new RuntimeException("Timeout"));
        assertThat(fallback.getServiceStatus()).isEqualTo("FALLBACK_USER_SERVICE_UNAVAILABLE");
        assertThat(fallback.getCreator().getName()).contains("User Service Unavailable");
    }
}
