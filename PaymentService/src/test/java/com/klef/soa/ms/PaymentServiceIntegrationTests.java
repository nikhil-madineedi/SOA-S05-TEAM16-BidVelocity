package com.klef.soa.ms;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import com.klef.soa.ms.client.AuctionServiceClient;
import com.klef.soa.ms.client.BiddingServiceClient;
import com.klef.soa.ms.dto.BidResponse;
import com.klef.soa.ms.entity.Payment;
import com.klef.soa.ms.repository.PaymentRepository;
import com.klef.soa.ms.security.JwtService;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

@SpringBootTest
@Transactional
class PaymentServiceIntegrationTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @MockitoBean
    private AuctionServiceClient auctionServiceClient;

    @MockitoBean
    private BiddingServiceClient biddingServiceClient;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        paymentRepository.deleteAll();
        circuitBreakerRegistry.circuitBreaker("auctionServiceBreaker").reset();
        circuitBreakerRegistry.circuitBreaker("biddingServiceBreaker").reset();
    }

    @Test
    @DisplayName("Integration: Highest bidder pays via /payments, outbid user gets 403, and ADMIN manages records")
    void testPaymentCrudAndRoleAuthorization() throws Exception {
        String winnerToken = jwtService.generateToken("winner@example.com", 15L, "ROLE_CUSTOMER");
        String outbidToken = jwtService.generateToken("outbid@example.com", 99L, "ROLE_CUSTOMER");
        String adminToken = jwtService.generateToken("admin@example.com", 1L, "ROLE_ADMIN");

        when(biddingServiceClient.getHighestBid(eq(501L), any()))
                .thenReturn(BidResponse.builder()
                        .bidId(11L)
                        .auctionId(501L)
                        .userId(15L)
                        .bidAmount(3500.0)
                        .status("ACTIVE")
                        .build());
        doNothing().when(auctionServiceClient).closeAuction(eq(501L), any());

        // Outbid user (userId=99) is forbidden from eligibility check & payment (even if spoofing winnerId=15)
        mockMvc.perform(get("/payments/verify-winner/501")
                        .header("Authorization", "Bearer " + outbidToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value(
                        "Only the highest bidder (user ID: 15) is authorized to access payment for auction 501"));

        Payment spoofedPayment = Payment.builder()
                .auctionId(501L)
                .winnerId(15L)
                .amount(BigDecimal.valueOf(3500.00))
                .paymentMethod("CARD")
                .build();

        mockMvc.perform(post("/payments")
                        .header("Authorization", "Bearer " + outbidToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(spoofedPayment)))
                .andExpect(status().isForbidden());

        // Highest bidder (userId=15) passes verify-winner and payment succeeds
        mockMvc.perform(get("/payments/verify-winner/501")
                        .header("Authorization", "Bearer " + winnerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(true))
                .andExpect(jsonPath("$.highestBidderId").value(15));

        Payment payment = Payment.builder()
                .auctionId(501L)
                .winnerId(15L)
                .amount(BigDecimal.valueOf(3500.00))
                .paymentMethod("CARD")
                .build();

        MvcResult created = mockMvc.perform(post("/payments")
                        .header("Authorization", "Bearer " + winnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payment)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentStatus").value("SUCCESS"))
                .andExpect(jsonPath("$.transactionId").exists())
                .andReturn();

        Long paymentId = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.paymentId")).longValue();

        mockMvc.perform(get("/payments/" + paymentId)
                        .header("Authorization", "Bearer " + winnerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.auctionId").value(501));

        // CUSTOMER forbidden from listing all or deleting payments
        mockMvc.perform(get("/payments")
                        .header("Authorization", "Bearer " + winnerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/payments/" + paymentId)
                        .header("Authorization", "Bearer " + winnerToken))
                .andExpect(status().isForbidden());

        // ADMIN can list all and delete
        mockMvc.perform(get("/payments")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].paymentId").value(paymentId));

        mockMvc.perform(delete("/payments/" + paymentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Integration: Missing, Invalid, and Expired JWT rejected with 401")
    void testJwtSecurityEnforcement() throws Exception {
        mockMvc.perform(get("/payments/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        mockMvc.perform(get("/payments/1")
                        .header("Authorization", "Bearer invalid.token.here"))
                .andExpect(status().isUnauthorized());

        String expired = jwtService.generateTokenWithExpiration("winner@example.com", 15L, "ROLE_CUSTOMER", -60_000L);
        mockMvc.perform(get("/payments/1")
                        .header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("JWT token has expired"));
    }

    @Test
    @DisplayName("Integration: Validation errors return 400 and Missing payment returns 404")
    void testValidationAndNotFound() throws Exception {
        String token = jwtService.generateToken("winner@example.com", 15L, "ROLE_CUSTOMER");

        Payment invalid = Payment.builder()
                .auctionId(null)
                .winnerId(null)
                .amount(BigDecimal.ZERO)
                .paymentMethod("")
                .build();

        mockMvc.perform(post("/payments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.auctionId").exists())
                .andExpect(jsonPath("$.errors.amount").exists());

        mockMvc.perform(get("/payments/99999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Payment not found with ID: 99999"));
    }

    @Test
    @DisplayName("Integration: Circuit Breaker fallback preserves payment when AuctionService is offline, and blocks payment with 503 when BiddingService is offline")
    void testCircuitBreakerFallbackOnAuctionClose() throws Exception {
        String token = jwtService.generateToken("winner@example.com", 15L, "ROLE_CUSTOMER");

        when(biddingServiceClient.getHighestBid(eq(888L), any()))
                .thenReturn(BidResponse.builder()
                        .bidId(12L)
                        .auctionId(888L)
                        .userId(15L)
                        .bidAmount(999.0)
                        .status("ACTIVE")
                        .build());

        doThrow(new RuntimeException("Connection refused"))
                .when(auctionServiceClient).closeAuction(eq(888L), any());

        Payment payment = Payment.builder()
                .auctionId(888L)
                .winnerId(15L)
                .amount(BigDecimal.valueOf(999.00))
                .paymentMethod("NET_BANKING")
                .build();

        mockMvc.perform(post("/payments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payment)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.auctionId").value(888))
                .andExpect(jsonPath("$.paymentStatus").value("SUCCESS"));

        // When BiddingService is offline, fail closed with 503 Service Unavailable
        when(biddingServiceClient.getHighestBid(eq(889L), any()))
                .thenThrow(new RuntimeException("Connection refused"));

        Payment blockedPayment = Payment.builder()
                .auctionId(889L)
                .winnerId(15L)
                .amount(BigDecimal.valueOf(999.00))
                .paymentMethod("NET_BANKING")
                .build();

        mockMvc.perform(post("/payments")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(blockedPayment)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(
                        "Bidding service is currently unavailable to verify the highest bidder for auction 889. Circuit breaker fallback activated."));
    }
}
