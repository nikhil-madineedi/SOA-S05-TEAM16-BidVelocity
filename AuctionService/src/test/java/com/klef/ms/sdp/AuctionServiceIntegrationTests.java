package com.klef.ms.sdp;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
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
import com.klef.ms.sdp.client.UserServiceClient;
import com.klef.ms.sdp.dto.AuctionRequest;
import com.klef.ms.sdp.dto.UserResponse;
import com.klef.ms.sdp.entity.Auction;
import com.klef.ms.sdp.entity.AuctionStatus;
import com.klef.ms.sdp.repository.AuctionRepository;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

@SpringBootTest
@Transactional
class AuctionServiceIntegrationTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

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

    private String generateToken(String email, Long userId, String role, long expirationOffsetMs) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .setSubject(email)
                .claim("userId", userId)
                .claim("role", role)
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + expirationOffsetMs))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
    }

    @Test
    @DisplayName("Integration: Full Auction CRUD and Start/Close Lifecycle with Valid JWT")
    void testAuctionCrudAndLifecycle() throws Exception {
        String customerToken = generateToken("cust@example.com", 5L, "ROLE_CUSTOMER", 300_000L);
        String adminToken = generateToken("admin@example.com", 1L, "ROLE_ADMIN", 300_000L);

        AuctionRequest req = AuctionRequest.builder()
                .itemName("MacBook Pro M4")
                .description("Brand new sealed")
                .startingPrice(1800.0)
                .startTime(LocalDateTime.now())
                .endTime(LocalDateTime.now().plusDays(3))
                .createdBy(5L)
                .build();

        MvcResult createResult = mockMvc.perform(post("/auction/add")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.itemName").value("MacBook Pro M4"))
                .andReturn();

        Long auctionId = ((Number) JsonPath.read(createResult.getResponse().getContentAsString(), "$.id")).longValue();

        mockMvc.perform(put("/auction/start/" + auctionId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(put("/auction/close/" + auctionId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        // CUSTOMER forbidden from deleting
        mockMvc.perform(delete("/auction/delete/" + auctionId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // ADMIN allowed to delete
        mockMvc.perform(delete("/auction/delete/" + auctionId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Integration: Rejects invalid AuctionRequest with 400 Bad Request")
    void testValidationErrorsReturn400() throws Exception {
        String token = generateToken("cust@example.com", 5L, "ROLE_CUSTOMER", 300_000L);

        AuctionRequest invalid = AuctionRequest.builder()
                .itemName("")
                .description("")
                .startingPrice(-10.0)
                .build();

        mockMvc.perform(post("/auction/add")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.itemName").exists())
                .andExpect(jsonPath("$.errors.startingPrice").exists());
    }

    @Test
    @DisplayName("Integration: Missing, Invalid, and Expired JWT rejected with 401")
    void testJwtSecurityEnforcement() throws Exception {
        mockMvc.perform(get("/auction/displayall"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));

        mockMvc.perform(put("/auction/close/1")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());

        String expired = generateToken("cust@example.com", 5L, "ROLE_CUSTOMER", -60_000L);
        mockMvc.perform(get("/auction/displayall")
                        .header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("JWT token has expired"));
    }

    @Test
    @DisplayName("Integration: Auction -> User Feign enrichment succeeds and falls back when offline")
    void testAuctionWithCreatorSuccessAndFallback() throws Exception {
        String token = generateToken("cust@example.com", 10L, "ROLE_CUSTOMER", 300_000L);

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
    }
}
