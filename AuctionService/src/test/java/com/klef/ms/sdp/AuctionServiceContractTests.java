package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

import com.klef.ms.sdp.client.UserServiceClient;
import com.klef.ms.sdp.dto.UserResponse;
import com.klef.ms.sdp.entity.Auction;
import com.klef.ms.sdp.entity.AuctionStatus;
import com.klef.ms.sdp.repository.AuctionRepository;
import com.sun.net.httpserver.HttpServer;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

@SpringBootTest
@Transactional
class AuctionServiceContractTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private AuctionRepository auctionRepository;

    @Value("${jwt.secret}")
    private String jwtSecret;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        auctionRepository.deleteAll();
    }

    private String generateToken() {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .setSubject("contract@example.com")
                .claim("userId", 1L)
                .claim("role", "ROLE_CUSTOMER")
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + 300_000L))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
    }

    @Test
    @DisplayName("Producer Contract: GET /auction/creator/{userId} & PUT /auction/close/{id} match consumer expectations")
    void verifyAuctionProducerContracts() throws Exception {
        Auction saved = auctionRepository.save(Auction.builder()
                .itemName("Contract Item")
                .description("Contract Desc")
                .startingPrice(750.0)
                .startTime(LocalDateTime.now())
                .endTime(LocalDateTime.now().plusDays(1))
                .status(AuctionStatus.ACTIVE)
                .createdBy(7L)
                .build());

        String token = generateToken();

        mockMvc.perform(get("/auction/creator/7")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(saved.getId()))
                .andExpect(jsonPath("$[0].itemName").value("Contract Item"))
                .andExpect(jsonPath("$[0].startingPrice").value(750.0))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].createdBy").value(7));

        mockMvc.perform(put("/auction/close/" + saved.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(saved.getId()))
                .andExpect(jsonPath("$.status").value("CLOSED"));
    }

    @Test
    @DisplayName("Consumer Contract: UserServiceClient deserializes GET /user/display/{id} with Authorization header")
    void verifyUserServiceClientConsumerContract() throws Exception {
        AtomicReference<String> capturedAuth = new AtomicReference<>();
        AtomicReference<String> capturedPath = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/user/display/", exchange -> {
            capturedPath.set(exchange.getRequestURI().getPath());
            capturedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String payload = """
                    {
                      "id": 9,
                      "name": "Rahul",
                      "email": "rahul@example.com",
                      "contact": "9876543210",
                      "role": "CUSTOMER"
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
            UserServiceClient client = new FeignClientBuilder(applicationContext)
                    .forType(UserServiceClient.class, "user-service")
                    .url("http://localhost:" + port)
                    .build();

            UserResponse user = client.getUserById(9L, "Bearer test-token-123");

            assertThat(capturedPath.get()).isEqualTo("/user/display/9");
            assertThat(capturedAuth.get()).isEqualTo("Bearer test-token-123");
            assertThat(user.getId()).isEqualTo(9L);
            assertThat(user.getName()).isEqualTo("Rahul");
            assertThat(user.getRole()).isEqualTo("CUSTOMER");
        } finally {
            server.stop(0);
        }
    }
}
