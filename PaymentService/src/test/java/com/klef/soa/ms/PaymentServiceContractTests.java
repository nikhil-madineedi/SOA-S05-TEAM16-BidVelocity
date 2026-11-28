package com.klef.soa.ms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.FeignClientBuilder;
import org.springframework.context.ApplicationContext;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.klef.soa.ms.client.AuctionServiceClient;
import com.klef.soa.ms.client.BiddingServiceClient;
import com.klef.soa.ms.dto.BidResponse;
import com.klef.soa.ms.entity.Payment;
import com.klef.soa.ms.repository.PaymentRepository;
import com.klef.soa.ms.security.JwtService;
import com.sun.net.httpserver.HttpServer;

@SpringBootTest
@Transactional
class PaymentServiceContractTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        paymentRepository.deleteAll();
    }

    @Test
    @DisplayName("Producer Contract: GET /payments/{id} returns expected Payment JSON schema")
    void verifyPaymentProducerContract() throws Exception {
        Payment saved = paymentRepository.save(Payment.builder()
                .auctionId(300L)
                .winnerId(22L)
                .amount(BigDecimal.valueOf(1999.99))
                .paymentStatus("SUCCESS")
                .paymentMethod("UPI")
                .paymentDate(LocalDateTime.now())
                .transactionId("TXN-CONTRACT-1")
                .build());

        String token = jwtService.generateToken("winner@example.com", 22L, "ROLE_CUSTOMER");

        mockMvc.perform(get("/payments/" + saved.getPaymentId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentId").value(saved.getPaymentId()))
                .andExpect(jsonPath("$.auctionId").value(300))
                .andExpect(jsonPath("$.winnerId").value(22))
                .andExpect(jsonPath("$.paymentStatus").value("SUCCESS"))
                .andExpect(jsonPath("$.transactionId").value("TXN-CONTRACT-1"));
    }

    @Test
    @DisplayName("Consumer Contract: AuctionServiceClient sends PUT /auction/close/{id} with Authorization header")
    void verifyAuctionCloseConsumerContract() throws Exception {
        AtomicReference<String> capturedMethod = new AtomicReference<>();
        AtomicReference<String> capturedPath = new AtomicReference<>();
        AtomicReference<String> capturedAuth = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/auction/close/", exchange -> {
            capturedMethod.set(exchange.getRequestMethod());
            capturedPath.set(exchange.getRequestURI().getPath());
            capturedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String payload = "{\"id\":300,\"status\":\"CLOSED\"}";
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
            AuctionServiceClient client = new FeignClientBuilder(applicationContext)
                    .forType(AuctionServiceClient.class, "auction-service")
                    .url("http://localhost:" + port)
                    .build();

            client.closeAuction(300L, "Bearer payment-contract-jwt");

            assertThat(capturedMethod.get()).isEqualTo("PUT");
            assertThat(capturedPath.get()).isEqualTo("/auction/close/300");
            assertThat(capturedAuth.get()).isEqualTo("Bearer payment-contract-jwt");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Consumer Contract: BiddingServiceClient deserializes GET /bid/highest/{auctionId} with Authorization header")
    void verifyHighestBidConsumerContract() throws Exception {
        AtomicReference<String> capturedPath = new AtomicReference<>();
        AtomicReference<String> capturedAuth = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/bid/highest/", exchange -> {
            capturedPath.set(exchange.getRequestURI().getPath());
            capturedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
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
            BiddingServiceClient client = new FeignClientBuilder(applicationContext)
                    .forType(BiddingServiceClient.class, "bidding-service")
                    .url("http://localhost:" + port)
                    .build();

            BidResponse highest = client.getHighestBid(300L, "Bearer bid-winner-jwt");

            assertThat(capturedPath.get()).isEqualTo("/bid/highest/300");
            assertThat(capturedAuth.get()).isEqualTo("Bearer bid-winner-jwt");
            assertThat(highest.getUserId()).isEqualTo(22L);
            assertThat(highest.getBidAmount()).isEqualTo(2500.0);
        } finally {
            server.stop(0);
        }
    }
}
