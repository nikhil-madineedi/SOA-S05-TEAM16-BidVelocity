package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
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

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

@SpringBootTest
@Transactional
class AuctionCommunicationTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private AuctionRepository auctionRepository;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @MockitoBean
    private UserServiceClient userServiceClient;

    @Value("${jwt.secret}")
    private String jwtSecret;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        auctionRepository.deleteAll();
        circuitBreakerRegistry.circuitBreaker("userServiceBreaker").reset();
    }

    private String generateToken() {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .setSubject("cust@example.com")
                .claim("userId", 10L)
                .claim("role", "ROLE_CUSTOMER")
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + 300_000L))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
    }

    @Test
    @DisplayName("AuctionService -> UserService: Feign Contract, Enrichment, and Circuit Breaker Fallback")
    void auctionToUserCommunicationAndContract() throws Exception {
        String token = generateToken();

        Auction auction = auctionRepository.save(Auction.builder()
                .itemName("Oil Painting")
                .description("Original")
                .startingPrice(950.0)
                .startTime(LocalDateTime.now())
                .endTime(LocalDateTime.now().plusDays(2))
                .status(AuctionStatus.ACTIVE)
                .createdBy(10L)
                .build());

        when(userServiceClient.getUserById(eq(10L), any())).thenReturn(UserResponse.builder()
                .id(10L)
                .name("Kiran")
                .email("kiran@example.com")
                .contact("9876543210")
                .role("CUSTOMER")
                .build());

        mockMvc.perform(get("/auction/display-with-creator/" + auction.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceStatus").value("USER_SERVICE_AVAILABLE"))
                .andExpect(jsonPath("$.creator.name").value("Kiran"));

        when(userServiceClient.getUserById(eq(10L), any()))
                .thenThrow(new RuntimeException("User service down"));

        mockMvc.perform(get("/auction/display-with-creator/" + auction.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceStatus").value("FALLBACK_USER_SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.creator.name").value("User Service Unavailable (Fallback)"));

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
            UserServiceClient contractClient = new FeignClientBuilder(applicationContext)
                    .forType(UserServiceClient.class, "user-service")
                    .url("http://localhost:" + server.getAddress().getPort())
                    .build();

            UserResponse user = contractClient.getUserById(9L, "Bearer test-token-123");

            assertThat(capturedPath.get()).isEqualTo("/user/display/9");
            assertThat(capturedAuth.get()).isEqualTo("Bearer test-token-123");
            assertThat(user.getName()).isEqualTo("Rahul");
        } finally {
            server.stop(0);
        }
    }
}
