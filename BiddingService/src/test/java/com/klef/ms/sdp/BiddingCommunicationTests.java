package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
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
import com.klef.ms.sdp.client.AuctionServiceClient;
import com.klef.ms.sdp.client.PaymentServiceClient;
import com.klef.ms.sdp.dto.AuctionEntryRequest;
import com.klef.ms.sdp.dto.AuctionEntryResponse;
import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.dto.BidRequest;
import com.klef.ms.sdp.repository.BidRepository;
import com.sun.net.httpserver.HttpServer;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

@SpringBootTest
@Transactional
class BiddingCommunicationTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ApplicationContext applicationContext;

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

    private String generateToken() {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .setSubject("bidder@example.com")
                .claim("userId", 25L)
                .claim("role", "ROLE_CUSTOMER")
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + 300_000L))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
    }

    @Test
    @DisplayName("BiddingService -> AuctionService & PaymentService: Feign Contracts and Circuit Breaker Fallbacks")
    void biddingToAuctionCommunicationAndContract() throws Exception {
        String token = generateToken();

        when(auctionServiceClient.getAuctionById(eq(202L), any()))
                .thenThrow(new RuntimeException("Connection refused"));

        mockMvc.perform(post("/bid/add")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BidRequest(202L, 500.0))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(
                        "Auction service is currently unavailable to validate auction 202. Circuit breaker fallback activated."));

        mockMvc.perform(get("/bid/auction-with-bids/202")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceStatus").value("FALLBACK_AUCTION_SERVICE_UNAVAILABLE"));

        when(auctionServiceClient.getAuctionById(eq(203L), any())).thenReturn(AuctionResponse.builder()
                .id(203L)
                .itemName("Watch")
                .startingPrice(400.0)
                .startTime(LocalDateTime.now())
                .endTime(LocalDateTime.now().plusDays(1))
                .status("ACTIVE")
                .createdBy(5L)
                .build());
        when(paymentServiceClient.ensureAuctionEntryPass(any(), any()))
                .thenThrow(new RuntimeException("Payment service down"));

        mockMvc.perform(post("/bid/add")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new BidRequest(203L, 500.0))))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value(
                        "Payment service is currently unavailable to verify 25% auction entry deposit for auction 203. Circuit breaker fallback activated."));

        AtomicReference<String> capturedAuctionAuth = new AtomicReference<>();
        AtomicReference<String> capturedAuctionPath = new AtomicReference<>();
        AtomicReference<String> capturedWalletAuth = new AtomicReference<>();
        AtomicReference<String> capturedWalletPath = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/auction/display/", exchange -> {
            capturedAuctionPath.set(exchange.getRequestURI().getPath());
            capturedAuctionAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String payload = """
                    {
                      "id": 50,
                      "itemName": "Mac Studio",
                      "description": "M2 Ultra",
                      "startingPrice": 2000.0,
                      "startTime": "2026-11-28T10:00:00",
                      "endTime": "2026-12-02T10:00:00",
                      "status": "ACTIVE",
                      "createdBy": 3
                    }
                    """;
            byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.createContext("/wallet/enter", exchange -> {
            capturedWalletPath.set(exchange.getRequestURI().getPath());
            capturedWalletAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String payload = """
                    {
                      "id": 11,
                      "auctionId": 50,
                      "userId": 25,
                      "depositAmount": 500.00,
                      "status": "ACTIVE",
                      "availableBalance": 1500.00,
                      "lockedBalance": 500.00,
                      "message": "25% auction entry deposit locked. Auction entry pass activated."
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

            AuctionResponse auction = auctionContract.getAuctionById(50L, "Bearer bid-contract-jwt");
            assertThat(capturedAuctionPath.get()).isEqualTo("/auction/display/50");
            assertThat(capturedAuctionAuth.get()).isEqualTo("Bearer bid-contract-jwt");
            assertThat(auction.getStatus()).isEqualTo("ACTIVE");

            PaymentServiceClient paymentContract = new FeignClientBuilder(applicationContext)
                    .forType(PaymentServiceClient.class, "payment-service")
                    .url("http://localhost:" + port)
                    .build();

            AuctionEntryResponse entry = paymentContract.ensureAuctionEntryPass(
                    new AuctionEntryRequest(50L, new BigDecimal("2000.00")), "Bearer bid-contract-jwt");
            assertThat(capturedWalletPath.get()).isEqualTo("/wallet/enter");
            assertThat(capturedWalletAuth.get()).isEqualTo("Bearer bid-contract-jwt");
            assertThat(entry.getDepositAmount()).isEqualByComparingTo("500.00");
            assertThat(entry.getStatus()).isEqualTo("ACTIVE");
        } finally {
            server.stop(0);
        }
    }
}
