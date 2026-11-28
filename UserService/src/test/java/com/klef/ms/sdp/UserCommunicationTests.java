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
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.FeignClientBuilder;
import org.springframework.context.ApplicationContext;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.klef.ms.sdp.client.AuctionServiceClient;
import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.entity.Role;
import com.klef.ms.sdp.entity.User;
import com.klef.ms.sdp.repository.UserRepository;
import com.klef.ms.sdp.security.JwtUtil;
import com.sun.net.httpserver.HttpServer;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

@SpringBootTest
@Transactional
class UserCommunicationTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @MockitoBean
    private AuctionServiceClient auctionServiceClient;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        userRepository.deleteAll();
        circuitBreakerRegistry.circuitBreaker("auctionServiceBreaker").reset();
    }

    @Test
    @DisplayName("UserService -> AuctionService: Feign Contract, Enrichment, and Circuit Breaker Fallback")
    void userToAuctionCommunicationAndContract() throws Exception {
        User saved = userRepository.save(User.builder()
                .name("Auction Creator")
                .email("creator@example.com")
                .password("encoded")
                .contact("9876540003")
                .role(Role.CUSTOMER)
                .build());
        String token = jwtUtil.generateToken(saved);

        AuctionResponse auction = AuctionResponse.builder()
                .id(55L)
                .itemName("Rare Painting")
                .description("Oil on canvas")
                .startingPrice(3000.0)
                .startTime(LocalDateTime.now())
                .endTime(LocalDateTime.now().plusDays(2))
                .status("ACTIVE")
                .createdBy(saved.getId())
                .build();

        when(auctionServiceClient.getAuctionsByCreator(eq(saved.getId()), any()))
                .thenReturn(List.of(auction));

        mockMvc.perform(get("/user/display-with-auctions/" + saved.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceStatus").value("AUCTION_SERVICE_AVAILABLE"))
                .andExpect(jsonPath("$.auctions[0].itemName").value("Rare Painting"));

        when(auctionServiceClient.getAuctionsByCreator(eq(saved.getId()), any()))
                .thenThrow(new RuntimeException("Connection refused"));

        mockMvc.perform(get("/user/display-with-auctions/" + saved.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceStatus").value("FALLBACK_AUCTION_SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.auctions").isEmpty());

        AtomicReference<String> capturedAuth = new AtomicReference<>();
        AtomicReference<String> capturedPath = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/auction/creator/", exchange -> {
            capturedPath.set(exchange.getRequestURI().getPath());
            capturedAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            String payload = """
                    [
                      {
                        "id": 101,
                        "itemName": "Vintage Rolex",
                        "description": "1975 automatic",
                        "startingPrice": 2500.0,
                        "startTime": "2026-11-28T10:00:00",
                        "endTime": "2026-12-01T10:00:00",
                        "status": "ACTIVE",
                        "createdBy": 7
                      }
                    ]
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
            AuctionServiceClient contractClient = new FeignClientBuilder(applicationContext)
                    .forType(AuctionServiceClient.class, "auction-service")
                    .url("http://localhost:" + server.getAddress().getPort())
                    .build();

            List<AuctionResponse> auctions = contractClient.getAuctionsByCreator(7L, "Bearer sample-contract-jwt");

            assertThat(capturedPath.get()).isEqualTo("/auction/creator/7");
            assertThat(capturedAuth.get()).isEqualTo("Bearer sample-contract-jwt");
            assertThat(auctions).hasSize(1);
            assertThat(auctions.get(0).getItemName()).isEqualTo("Vintage Rolex");
        } finally {
            server.stop(0);
        }
    }
}
