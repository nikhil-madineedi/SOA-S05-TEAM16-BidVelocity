package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.klef.ms.sdp.client.AuctionServiceClient;
import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.dto.LoginRequest;
import com.klef.ms.sdp.dto.RegisterRequest;
import com.klef.ms.sdp.dto.UserResponse;
import com.klef.ms.sdp.dto.UserWithAuctionsResponse;
import com.klef.ms.sdp.entity.Role;
import com.klef.ms.sdp.entity.User;
import com.klef.ms.sdp.exception.ResourceNotFoundException;
import com.klef.ms.sdp.exception.UnauthorizedException;
import com.klef.ms.sdp.repository.UserRepository;
import com.klef.ms.sdp.security.JwtUtil;
import com.klef.ms.sdp.service.UserServiceImpl;

@ExtendWith(MockitoExtension.class)
class UserServiceImplUnitTest {

    @Mock
    private UserRepository repository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private AuctionServiceClient auctionServiceClient;

    @InjectMocks
    private UserServiceImpl userService;

    @Test
    @DisplayName("Unit: saveUser defaults null role to CUSTOMER and encodes password")
    void saveUserDefaultsRoleAndEncodesPassword() {
        RegisterRequest req = RegisterRequest.builder()
                .name("Riya")
                .email("riya@example.com")
                .password("Plain123")
                .contact("9876543210")
                .role(null)
                .build();

        when(repository.existsByEmail("riya@example.com")).thenReturn(false);
        when(repository.existsByContact("9876543210")).thenReturn(false);
        when(passwordEncoder.encode("Plain123")).thenReturn("$2a$10$encoded");
        when(repository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(1L);
            return u;
        });

        UserResponse res = userService.saveUser(req);

        assertThat(res.getId()).isEqualTo(1L);
        assertThat(res.getRole()).isEqualTo("CUSTOMER");
        verify(passwordEncoder).encode("Plain123");
    }

    @Test
    @DisplayName("Unit: saveUser rejects duplicate contact number")
    void saveUserRejectsDuplicateContact() {
        RegisterRequest req = RegisterRequest.builder()
                .name("Riya")
                .email("riya@example.com")
                .password("Plain123")
                .contact("9876543210")
                .build();

        when(repository.existsByEmail("riya@example.com")).thenReturn(false);
        when(repository.existsByContact("9876543210")).thenReturn(true);

        assertThatThrownBy(() -> userService.saveUser(req))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Contact number already registered");
    }

    @Test
    @DisplayName("Unit: userLogin returns JWT token on valid credentials and throws Unauthorized on mismatch")
    void userLoginSuccessAndFailure() {
        User user = User.builder()
                .id(10L)
                .name("Admin")
                .email("admin@example.com")
                .contact("9998887776")
                .password("$2a$10$hash")
                .role(Role.ADMIN)
                .build();

        when(repository.findByEmail("admin@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Pass123", "$2a$10$hash")).thenReturn(true);
        when(passwordEncoder.matches("Wrong", "$2a$10$hash")).thenReturn(false);
        when(jwtUtil.generateToken(user)).thenReturn("signed.jwt.token");

        UserResponse res = userService.userLogin(new LoginRequest("admin@example.com", "Pass123"));
        assertThat(res.getToken()).isEqualTo("signed.jwt.token");
        assertThat(res.getRole()).isEqualTo("ADMIN");

        assertThatThrownBy(() -> userService.userLogin(new LoginRequest("admin@example.com", "Wrong")))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    @DisplayName("Unit: getUserById throws ResourceNotFoundException when missing")
    void getUserByIdNotFound() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getUserById(999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Unit: getUserWithAuctions returns enriched auctions and fallback returns safe status")
    void getUserWithAuctionsAndFallback() {
        User user = User.builder()
                .id(5L)
                .name("Seller")
                .email("seller@example.com")
                .contact("9876500001")
                .password("hash")
                .role(Role.CUSTOMER)
                .build();

        AuctionResponse auction = AuctionResponse.builder()
                .id(100L)
                .itemName("Vintage Camera")
                .startingPrice(500.0)
                .status("ACTIVE")
                .createdBy(5L)
                .build();

        when(repository.findById(5L)).thenReturn(Optional.of(user));
        when(auctionServiceClient.getAuctionsByCreator(5L, "Bearer tok")).thenReturn(List.of(auction));

        UserWithAuctionsResponse normal = userService.getUserWithAuctions(5L, "Bearer tok");
        assertThat(normal.getServiceStatus()).isEqualTo("AUCTION_SERVICE_AVAILABLE");
        assertThat(normal.getAuctions()).hasSize(1);

        UserWithAuctionsResponse fallback = userService.getAuctionDetailsFallback(
                5L, "Bearer tok", new RuntimeException("Connection refused"));
        assertThat(fallback.getServiceStatus()).isEqualTo("FALLBACK_AUCTION_SERVICE_UNAVAILABLE");
        assertThat(fallback.getAuctions()).isEmpty();
        assertThat(fallback.getMessage()).contains("Connection refused");
    }
}
