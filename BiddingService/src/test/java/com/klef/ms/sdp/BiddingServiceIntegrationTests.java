package com.klef.ms.sdp;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.klef.ms.sdp.client.AuctionServiceClient;
import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.dto.BidRequest;
import com.klef.ms.sdp.repository.BidRepository;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

@SpringBootTest
@Transactional
class BiddingServiceIntegrationTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private BidRepository bidRepository;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @MockitoBean
    private AuctionServiceClient auctionServiceClient;

    @Value("${jwt.secret}")
    private String jwtSecret;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        bidRepository.deleteAll();
        circuitBreakerRegistry.circuitBreaker("auctionServiceBreaker").reset();
    }

    private String generateToken(String email, Long userId, String role, long offsetMs) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .setSubject(email)
                .claim("userId", userId)
                .claim("role", role)
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + offsetMs))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
    }

    @Test
    @DisplayName("Integration: Place bids, enforce highest bid increment, and query highest bid")
    void testPlaceBidAndQueryHighest() throws Exception {
        String customerToken = generateToken("bidder@example.com", 25L, "ROLE_CUSTOMER", 300_000L);

        when(auctionServiceClient.getAuctionById(eq(100L), any())).thenReturn(AuctionResponse.builder()
                .id(100L)
                .itemName("Gaming Rig")
                .startingPrice(1000.0)
                .startTime(LocalDateTime.now())
                .endTime(LocalDateTime.now().plusDays(2))
                .status("ACTIVE")
                .createdBy(5L)
                .build());

        mockMvc.perform(post("/bid/add")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BidRequest(100L, 1200.0))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.auctionId").value(100))
                .andExpect(jsonPath("$.userId").value(25))
                .andExpect(jsonPath("$.bidAmount").value(1200.0));

        // Lower or equal bid is rejected with 400
        mockMvc.perform(post("/bid/add")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BidRequest(100L, 1100.0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Bid amount must be higher than current highest bid: 1200.0"));

        // Higher bid succeeds
        mockMvc.perform(post("/bid/add")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BidRequest(100L, 1500.0))))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/bid/highest/100")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bidAmount").value(1500.0));
    }

    @Test
    @DisplayName("Integration: JWT Missing, Expired, Invalid (401) and Role-Based Authorization (403)")
    void testSecurityAndRoleEnforcement() throws Exception {
        mockMvc.perform(get("/bid/highest/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        String expired = generateToken("bidder@example.com", 25L, "ROLE_CUSTOMER", -60_000L);
        mockMvc.perform(get("/bid/highest/1")
                        .header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("JWT token has expired"));

        String customerToken = generateToken("bidder@example.com", 25L, "ROLE_CUSTOMER", 300_000L);
        mockMvc.perform(get("/bid/all")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        String adminToken = generateToken("admin@example.com", 1L, "ROLE_ADMIN", 300_000L);
        mockMvc.perform(get("/bid/all")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    @DisplayName("Integration: Invalid BidRequest returns 400 validation errors")
    void testInvalidBidRequestValidation() throws Exception {
        String customerToken = generateToken("bidder@example.com", 25L, "ROLE_CUSTOMER", 300_000L);

        mockMvc.perform(post("/bid/add")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BidRequest(null, -5.0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.auctionId").exists())
                .andExpect(jsonPath("$.errors.bidAmount").exists());
    }

    @Test
    @DisplayName("Integration: Circuit Breaker triggers 503 on addBid and graceful fallback on auction-with-bids")
    void testCircuitBreakerFallback() throws Exception {
        String customerToken = generateToken("bidder@example.com", 25L, "ROLE_CUSTOMER", 300_000L);

        when(auctionServiceClient.getAuctionById(eq(202L), any()))
                .thenThrow(new RuntimeException("Connection refused"));

        mockMvc.perform(post("/bid/add")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BidRequest(202L, 500.0))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(
                        "Auction service is currently unavailable to validate auction 202. Circuit breaker fallback activated."));

        mockMvc.perform(get("/bid/auction-with-bids/202")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceStatus").value("FALLBACK_AUCTION_SERVICE_UNAVAILABLE"));
    }
}
