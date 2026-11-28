package com.klef.soa.ms;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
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
class PaymentJwtSecurityTests {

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
    @DisplayName("PaymentService JWT: 401 Missing/Expired, 400 Validation, Highest-Bidder Enforcement, and 403/200 Roles")
    void paymentJwtHighestBidderAndRoleSecurity() throws Exception {
        mockMvc.perform(get("/payments/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        String expired = jwtService.generateTokenWithExpiration("winner@example.com", 15L, "ROLE_CUSTOMER", -60_000L);
        mockMvc.perform(get("/payments/1")
                        .header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("JWT token has expired"));

        String winnerToken = jwtService.generateToken("winner@example.com", 15L, "ROLE_CUSTOMER");
        String outbidToken = jwtService.generateToken("outbid@example.com", 99L, "ROLE_CUSTOMER");
        String adminToken = jwtService.generateToken("admin@example.com", 1L, "ROLE_ADMIN");

        Payment invalid = Payment.builder()
                .auctionId(null)
                .winnerId(null)
                .amount(BigDecimal.ZERO)
                .paymentMethod("")
                .build();

        mockMvc.perform(post("/payments")
                        .header("Authorization", "Bearer " + winnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.auctionId").exists());

        when(biddingServiceClient.getHighestBid(eq(501L), any()))
                .thenReturn(BidResponse.builder()
                        .bidId(11L)
                        .auctionId(501L)
                        .userId(15L)
                        .bidAmount(3500.0)
                        .status("ACTIVE")
                        .build());
        doNothing().when(auctionServiceClient).closeAuction(eq(501L), any());

        mockMvc.perform(get("/payments/verify-winner/501")
                        .header("Authorization", "Bearer " + outbidToken))
                .andExpect(status().isForbidden());

        Payment payment = Payment.builder()
                .auctionId(501L)
                .winnerId(15L)
                .amount(BigDecimal.valueOf(3500.00))
                .paymentMethod("CARD")
                .build();

        mockMvc.perform(post("/payments")
                        .header("Authorization", "Bearer " + outbidToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payment)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/payments/verify-winner/501")
                        .header("Authorization", "Bearer " + winnerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eligible").value(true));

        MvcResult created = mockMvc.perform(post("/payments")
                        .header("Authorization", "Bearer " + winnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payment)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentStatus").value("SUCCESS"))
                .andReturn();

        Long paymentId = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.paymentId")).longValue();

        mockMvc.perform(get("/payments")
                        .header("Authorization", "Bearer " + winnerToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/payments")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/payments/" + paymentId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }
}
