package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.OutputStream;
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
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.klef.ms.sdp.client.AuctionServiceClient;
import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.entity.Bid;
import com.klef.ms.sdp.repository.BidRepository;
import com.sun.net.httpserver.HttpServer;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

@SpringBootTest
@Transactional
class BiddingServiceContractTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private BidRepository bidRepository;

    @Value("${jwt.secret}")
    private String jwtSecret;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        bidRepository.deleteAll();
    }

    private String generateToken() {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .setSubject("contract@example.com")
                .claim("userId", 8L)
                .claim("role", "ROLE_CUSTOMER")
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + 300_000L))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
    }

    @Test
    @DisplayName("Producer Contract: GET /bid/highest/{auctionId} returns BidResponse contract schema")
    void verifyHighestBidProducerContract() throws Exception {
        Bid saved = bidRepository.save(Bid.builder()
                .auctionId(50L)
                .userId(8L)
                .bidAmount(2500.0)
                .bidTime(LocalDateTime.now())
                .status("ACTIVE")
                .build());

        mockMvc.perform(get("/bid/highest/50")
                        .header("Authorization", "Bearer " + generateToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bidId").value(saved.getBidId()))
                .andExpect(jsonPath("$.auctionId").value(50))
                .andExpect(jsonPath("$.userId").value(8))
                .andExpect(jsonPath("$.bidAmount").value(2500.0))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    @DisplayName("Consumer Contract: AuctionServiceClient deserializes GET /auction/display/{id} with Authorization header")
    void verifyAuctionServiceClientConsumerContract() throws Exception {
        AtomicReference<String> capturedAuth = new AtomicReference<>();
        AtomicReference<String> capturedPath = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/auction/display/", exchange -> {
            capturedPath.set(exchange.getRequestURI().getPath());
            capturedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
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
        server.start();

        try {
            int port = server.getAddress().getPort();
            AuctionServiceClient client = new FeignClientBuilder(applicationContext)
                    .forType(AuctionServiceClient.class, "auction-service")
                    .url("http://localhost:" + port)
                    .build();

            AuctionResponse auction = client.getAuctionById(50L, "Bearer bid-contract-jwt");

            assertThat(capturedPath.get()).isEqualTo("/auction/display/50");
            assertThat(capturedAuth.get()).isEqualTo("Bearer bid-contract-jwt");
            assertThat(auction.getId()).isEqualTo(50L);
            assertThat(auction.getStatus()).isEqualTo("ACTIVE");
            assertThat(auction.getStartingPrice()).isEqualTo(2000.0);
        } finally {
            server.stop(0);
        }
    }
}
