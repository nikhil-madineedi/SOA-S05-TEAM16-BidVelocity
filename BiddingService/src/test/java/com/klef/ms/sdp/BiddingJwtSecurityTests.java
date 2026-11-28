package com.klef.ms.sdp;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Map;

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
import com.klef.ms.sdp.client.PaymentServiceClient;
import com.klef.ms.sdp.dto.AuctionEntryResponse;
import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.dto.BidRequest;
import com.klef.ms.sdp.repository.BidRepository;

import feign.FeignException;
import feign.Request;
import feign.Request.HttpMethod;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

@SpringBootTest
@Transactional
class BiddingJwtSecurityTests {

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

    @MockitoBean
    private PaymentServiceClient paymentServiceClient;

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
        circuitBreakerRegistry.circuitBreaker("paymentServiceBreaker").reset();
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
    @DisplayName("BiddingService JWT: 401 Missing/Expired, 400 Validation, 25% Entry Pass Check, Bid Placement, and 403/200 Roles")
    void bidValidationJwtAndRoleSecurity() throws Exception {
        mockMvc.perform(get("/bid/highest/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        String expired = generateToken("bidder@example.com", 25L, "ROLE_CUSTOMER", -60_000L);
        mockMvc.perform(get("/bid/highest/1")
                        .header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("JWT token has expired"));

        String customerToken = generateToken("bidder@example.com", 25L, "ROLE_CUSTOMER", 300_000L);
        String adminToken = generateToken("admin@example.com", 1L, "ROLE_ADMIN", 300_000L);

        mockMvc.perform(post("/bid/add")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BidRequest(null, -5.0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.auctionId").exists());

        when(auctionServiceClient.getAuctionById(eq(100L), any())).thenReturn(AuctionResponse.builder()
                .id(100L)
                .itemName("Gaming Rig")
                .startingPrice(1000.0)
                .startTime(LocalDateTime.now())
                .endTime(LocalDateTime.now().plusDays(2))
                .status("ACTIVE")
                .createdBy(5L)
                .build());

        Request dummyReq = Request.create(HttpMethod.POST, "/wallet/enter", Map.of(), null, StandardCharsets.UTF_8, null);
        doThrow(new FeignException.BadRequest(
                "Bad Request",
                dummyReq,
                "{\"message\":\"Insufficient wallet balance for 25% auction entry deposit. Required: 250.00, Available: 50.00\"}".getBytes(StandardCharsets.UTF_8),
                Map.of()))
                .when(paymentServiceClient).ensureAuctionEntryPass(any(), any());

        mockMvc.perform(post("/bid/add")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BidRequest(100L, 1200.0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "Insufficient wallet balance for 25% auction entry deposit. Required: 250.00, Available: 50.00"));

        doReturn(AuctionEntryResponse.builder()
                .id(1L)
                .auctionId(100L)
                .userId(25L)
                .depositAmount(new BigDecimal("250.00"))
                .status("ACTIVE")
                .build())
                .when(paymentServiceClient).ensureAuctionEntryPass(any(), any());

        mockMvc.perform(post("/bid/add")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BidRequest(100L, 1200.0))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bidAmount").value(1200.0));

        mockMvc.perform(post("/bid/add")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BidRequest(100L, 1500.0))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bidAmount").value(1500.0));

        mockMvc.perform(post("/bid/add")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BidRequest(100L, 1100.0))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/bid/highest/100")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bidAmount").value(1500.0));

        mockMvc.perform(get("/bid/all")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/bid/all")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }
}
