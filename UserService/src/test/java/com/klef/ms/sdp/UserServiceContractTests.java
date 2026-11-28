package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.openfeign.FeignClientBuilder;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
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

@SpringBootTest
@Transactional
class UserServiceContractTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("Producer Contract: GET /user/display/{id} matches UserResponse schema consumed by AuctionService")
    void verifyGetUserByIdProducerContract() throws Exception {
        User saved = userRepository.save(User.builder()
                .name("Contract User")
                .email("contract@example.com")
                .contact("9876543219")
                .password(passwordEncoder.encode("Secret123"))
                .role(Role.CUSTOMER)
                .build());

        String token = jwtUtil.generateToken(saved);

        mockMvc.perform(get("/user/display/" + saved.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(saved.getId()))
                .andExpect(jsonPath("$.name").value("Contract User"))
                .andExpect(jsonPath("$.email").value("contract@example.com"))
                .andExpect(jsonPath("$.contact").value("9876543219"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("Consumer Contract: AuctionServiceClient deserializes GET /auction/creator/{userId} and propagates Authorization header")
    void verifyAuctionServiceClientConsumerContract() throws Exception {
        AtomicReference<String> capturedAuthHeader = new AtomicReference<>();
        AtomicReference<String> capturedPath = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/auction/creator/", exchange -> {
            capturedPath.set(exchange.getRequestURI().getPath());
            capturedAuthHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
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
            int port = server.getAddress().getPort();
            AuctionServiceClient client = new FeignClientBuilder(applicationContext)
                    .forType(AuctionServiceClient.class, "auction-service")
                    .url("http://localhost:" + port)
                    .build();

            List<AuctionResponse> auctions = client.getAuctionsByCreator(7L, "Bearer sample-contract-jwt");

            assertThat(capturedPath.get()).isEqualTo("/auction/creator/7");
            assertThat(capturedAuthHeader.get()).isEqualTo("Bearer sample-contract-jwt");
            assertThat(auctions).hasSize(1);
            assertThat(auctions.get(0).getId()).isEqualTo(101L);
            assertThat(auctions.get(0).getItemName()).isEqualTo("Vintage Rolex");
            assertThat(auctions.get(0).getStatus()).isEqualTo("ACTIVE");
            assertThat(auctions.get(0).getCreatedBy()).isEqualTo(7L);
        } finally {
            server.stop(0);
        }
    }
}
