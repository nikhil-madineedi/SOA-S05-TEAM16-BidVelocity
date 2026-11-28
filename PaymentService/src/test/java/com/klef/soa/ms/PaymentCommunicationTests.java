package com.klef.soa.ms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.FeignClientBuilder;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.klef.soa.ms.client.AuctionServiceClient;
import com.klef.soa.ms.client.BiddingServiceClient;
import com.klef.soa.ms.dto.BidResponse;
import com.klef.soa.ms.entity.Payment;
import com.klef.soa.ms.repository.PaymentRepository;
import com.klef.soa.ms.security.JwtService;
import com.sun.net.httpserver.HttpServer;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

@SpringBootTest
@Transactional
class PaymentCommunicationTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ApplicationContext applicationContext;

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
    @DisplayName("PaymentService -> BiddingService & AuctionService: Feign Contracts and Circuit Breaker Fallbacks")
    void paymentCommunicationContractsAndFallbacks() throws Exception {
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
                .andExpect(jsonPath("$.paymentStatus").value("SUCCESS"));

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
                .andExpect(status().isServiceUnavailable());

        AtomicReference<String> capturedMethod = new AtomicReference<>();
        AtomicReference<String> capturedPath = new AtomicReference<>();
        AtomicReference<String> capturedAuth = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/auction/close/", exchange -> {
            capturedMethod.set(exchange.getRequestMethod());
            capturedPath.set(exchange.getRequestURI().getPath());
            capturedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] bytes = "{\"id\":300,\"status\":\"CLOSED\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.createContext("/bid/highest/", exchange -> {
            String payload = """
                    {
                      "bidId": 45,
                      "auctionId": 300,
                      "userId": 22,
                      "bidAmount": 2500.0,
                      "bidTime": "2026-11-28T15:00:00",
                      "status": "ACTIVE"
                    }
                    """;
            byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();

        try {
            int port = server.getAddress().getPort();
            AuctionServiceClient auctionContract = new FeignClientBuilder(applicationContext)
                    .forType(AuctionServiceClient.class, "auction-service")
                    .url("http://localhost:" + port)
                    .build();
            auctionContract.closeAuction(300L, "Bearer payment-contract-jwt");

            assertThat(capturedMethod.get()).isEqualTo("PUT");
            assertThat(capturedPath.get()).isEqualTo("/auction/close/300");
            assertThat(capturedAuth.get()).isEqualTo("Bearer payment-contract-jwt");

            BiddingServiceClient biddingContract = new FeignClientBuilder(applicationContext)
                    .forType(BiddingServiceClient.class, "bidding-service")
                    .url("http://localhost:" + port)
                    .build();
            BidResponse highest = biddingContract.getHighestBid(300L, "Bearer payment-contract-jwt");
            assertThat(highest.getUserId()).isEqualTo(22L);
            assertThat(highest.getBidAmount()).isEqualTo(2500.0);
        } finally {
            server.stop(0);
        }
    }
}
