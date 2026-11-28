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
import com.klef.soa.ms.dto.AuctionEntryRequest;
import com.klef.soa.ms.dto.BidResponse;
import com.klef.soa.ms.dto.WalletDepositRequest;
import com.klef.soa.ms.entity.Payment;
import com.klef.soa.ms.repository.AuctionEntryPassRepository;
import com.klef.soa.ms.repository.PaymentRepository;
import com.klef.soa.ms.repository.WalletRepository;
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
    private WalletRepository walletRepository;

    @Autowired
    private AuctionEntryPassRepository passRepository;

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
        passRepository.deleteAll();
        walletRepository.deleteAll();
        paymentRepository.deleteAll();
        circuitBreakerRegistry.circuitBreaker("auctionServiceBreaker").reset();
        circuitBreakerRegistry.circuitBreaker("biddingServiceBreaker").reset();
    }

    @Test
    @DisplayName("PaymentService JWT: 401/403 Security, Wallet 25% Entry Pass Lock, Winner Settlement & Loser Refund")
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

        mockMvc.perform(post("/wallet/enter")
                        .header("Authorization", "Bearer " + winnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AuctionEntryRequest(501L, new BigDecimal("1000.00")))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/wallet/deposit")
                        .header("Authorization", "Bearer " + winnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new WalletDepositRequest(new BigDecimal("1000.00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableBalance").value(1000.00));

        mockMvc.perform(post("/wallet/deposit")
                        .header("Authorization", "Bearer " + outbidToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new WalletDepositRequest(new BigDecimal("500.00")))))
                .andExpect(status().isOk());

        mockMvc.perform(post("/wallet/enter")
                        .header("Authorization", "Bearer " + winnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AuctionEntryRequest(501L, new BigDecimal("1000.00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.depositAmount").value(250.00))
                .andExpect(jsonPath("$.availableBalance").value(750.00))
                .andExpect(jsonPath("$.lockedBalance").value(250.00));

        mockMvc.perform(post("/wallet/enter")
                        .header("Authorization", "Bearer " + winnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AuctionEntryRequest(501L, new BigDecimal("1000.00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lockedBalance").value(250.00));

        mockMvc.perform(post("/wallet/enter")
                        .header("Authorization", "Bearer " + outbidToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AuctionEntryRequest(501L, new BigDecimal("1000.00")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableBalance").value(250.00))
                .andExpect(jsonPath("$.lockedBalance").value(250.00));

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

        MvcResult created = mockMvc.perform(post("/payments")
                        .header("Authorization", "Bearer " + winnerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(payment)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentStatus").value("SUCCESS"))
                .andReturn();

        Long paymentId = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.paymentId")).longValue();

        mockMvc.perform(get("/wallet/my")
                        .header("Authorization", "Bearer " + outbidToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableBalance").value(500.00))
                .andExpect(jsonPath("$.lockedBalance").value(0.00))
                .andExpect(jsonPath("$.auctionPasses[0].status").value("REFUNDED"));

        mockMvc.perform(get("/wallet/my")
                        .header("Authorization", "Bearer " + winnerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lockedBalance").value(0.00))
                .andExpect(jsonPath("$.auctionPasses[0].status").value("SETTLED"));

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
