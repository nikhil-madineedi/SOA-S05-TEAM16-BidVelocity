package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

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
import com.klef.ms.sdp.client.AuctionServiceClient;
import com.klef.ms.sdp.dto.AuctionResponse;
import com.klef.ms.sdp.dto.LoginRequest;
import com.klef.ms.sdp.dto.RegisterRequest;
import com.klef.ms.sdp.entity.Role;
import com.klef.ms.sdp.entity.User;
import com.klef.ms.sdp.repository.UserRepository;
import com.klef.ms.sdp.security.JwtUtil;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;

@SpringBootTest
@Transactional
class UserServiceIntegrationTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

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
    @DisplayName("Requirement 6.1: Successful User Registration with BCrypt Password Hashing")
    void testSuccessfulUserRegistration() throws Exception {
        RegisterRequest request = RegisterRequest.builder()
                .name("Alice Smith")
                .email("alice@example.com")
                .password("SecurePass123!")
                .contact("9876543210")
                .role(Role.CUSTOMER)
                .build();

        mockMvc.perform(post("/user/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.name").value("Alice Smith"))
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.contact").value("9876543210"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.password").doesNotExist());

        // Verify password hashing in repository
        User savedUser = userRepository.findByEmail("alice@example.com").orElse(null);
        assertThat(savedUser).isNotNull();
        assertThat(savedUser.getPassword()).isNotEqualTo("SecurePass123!");
        assertThat(savedUser.getPassword()).startsWith("$2a$");
    }

    @Test
    @DisplayName("Requirement 6.2: Duplicate User Registration is Rejected with 400 Bad Request")
    void testDuplicateRegistrationFails() throws Exception {
        RegisterRequest request1 = RegisterRequest.builder()
                .name("Bob Jones")
                .email("bob@example.com")
                .password("Secret123")
                .contact("9123456780")
                .role(Role.CUSTOMER)
                .build();

        mockMvc.perform(post("/user/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request1)))
                .andExpect(status().isCreated());

        // Attempt duplicate registration with same email
        RegisterRequest duplicateRequest = RegisterRequest.builder()
                .name("Bob Duplicate")
                .email("bob@example.com")
                .password("AnotherSecret123")
                .contact("9988776655")
                .role(Role.CUSTOMER)
                .build();

        mockMvc.perform(post("/user/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(duplicateRequest)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Email already registered"));
    }

    @Test
    @DisplayName("Requirement 6.3: Invalid Registration Data Validation Fails with 400")
    void testInvalidRegistrationDataValidation() throws Exception {
        // Missing name, invalid email, invalid contact format
        RegisterRequest invalidRequest = RegisterRequest.builder()
                .name("")
                .email("not-an-email")
                .password("")
                .contact("12345")
                .role(Role.CUSTOMER)
                .build();

        mockMvc.perform(post("/user/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(invalidRequest)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Requirement 6.4: Successful Login Returns Signed JWT Token")
    void testSuccessfulLogin() throws Exception {
        RegisterRequest register = RegisterRequest.builder()
                .name("Charlie Brown")
                .email("charlie@example.com")
                .password("Password999")
                .contact("9876501234")
                .role(Role.CUSTOMER)
                .build();

        mockMvc.perform(post("/user/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated());

        LoginRequest login = new LoginRequest("charlie@example.com", "Password999");

        MvcResult result = mockMvc.perform(post("/user/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.email").value("charlie@example.com"))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();
        String token = JsonPath.read(responseBody, "$.token");
        assertThat(token).isNotEmpty();
        assertThat(token.split("\\.")).hasSize(3); // JWT format: header.payload.signature
    }

    @Test
    @DisplayName("Requirement 6.5: Login with Invalid Credentials Returns 401 Unauthorized")
    void testLoginWithInvalidCredentialsFails() throws Exception {
        RegisterRequest register = RegisterRequest.builder()
                .name("Diana Prince")
                .email("diana@example.com")
                .password("RightPassword")
                .contact("9876512345")
                .role(Role.CUSTOMER)
                .build();

        mockMvc.perform(post("/user/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isCreated());

        // Incorrect password
        LoginRequest wrongPass = new LoginRequest("diana@example.com", "WrongPassword");

        mockMvc.perform(post("/user/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(wrongPass)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid Email or Password"));

        // Unregistered email
        LoginRequest nonExistent = new LoginRequest("ghost@example.com", "SomePassword");

        mockMvc.perform(post("/user/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(nonExistent)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Requirement 6.6: Access Protected Endpoint with Valid JWT Returns 200 OK")
    void testAccessProtectedEndpointWithValidJwt() throws Exception {
        // Register an ADMIN
        RegisterRequest adminRegister = RegisterRequest.builder()
                .name("Admin User")
                .email("admin@example.com")
                .password("AdminPass123")
                .contact("9998887776")
                .role(Role.ADMIN)
                .build();

        mockMvc.perform(post("/user/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(adminRegister)))
                .andExpect(status().isCreated());

        // Login as ADMIN to get token
        LoginRequest login = new LoginRequest("admin@example.com", "AdminPass123");
        MvcResult loginResult = mockMvc.perform(post("/user/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();

        String token = JsonPath.read(loginResult.getResponse().getContentAsString(), "$.token");

        // Access protected ADMIN endpoint /user/displayall
        mockMvc.perform(get("/user/displayall")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    @DisplayName("Requirement 6.7: Protected Request Without Token is Rejected with 401")
    void testRejectionOfProtectedRequestWithoutToken() throws Exception {
        mockMvc.perform(get("/user/displayall"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    @DisplayName("Requirement 6.8: Protected Request With Invalid Token is Rejected with 401")
    void testRejectionOfProtectedRequestWithInvalidToken() throws Exception {
        mockMvc.perform(get("/user/displayall")
                .header("Authorization", "Bearer eyJhbGciOiJIUzI1NiJ9.invalid.signature"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"));
    }

    @Test
    @DisplayName("Requirement 6.9: Expired JWT Token is Rejected with 401 and Expiration Message")
    void testExpiredJwtTokenIsRejected() throws Exception {
        User customer = userRepository.save(User.builder()
                .name("Expired User")
                .email("expired@example.com")
                .password("encoded")
                .contact("9876540001")
                .role(Role.CUSTOMER)
                .build());

        String expiredToken = jwtUtil.generateTokenWithExpiration(customer, -60_000L);

        mockMvc.perform(get("/user/display/" + customer.getId())
                .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("JWT token has expired"));
    }

    @Test
    @DisplayName("Requirement 6.10: CUSTOMER Role Forbidden (403) on ADMIN Endpoints")
    void testCustomerForbiddenOnAdminEndpoints() throws Exception {
        RegisterRequest custReq = RegisterRequest.builder()
                .name("Regular Customer")
                .email("customer@example.com")
                .password("CustPass123")
                .contact("9876540002")
                .role(Role.CUSTOMER)
                .build();

        mockMvc.perform(post("/user/add")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(custReq)))
                .andExpect(status().isCreated());

        MvcResult loginResult = mockMvc.perform(post("/user/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("customer@example.com", "CustPass123"))))
                .andExpect(status().isOk())
                .andReturn();

        String token = JsonPath.read(loginResult.getResponse().getContentAsString(), "$.token");
        Long userId = ((Number) JsonPath.read(loginResult.getResponse().getContentAsString(), "$.id")).longValue();

        // CUSTOMER can access own profile
        mockMvc.perform(get("/user/display/" + userId)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // CUSTOMER cannot access ADMIN-only endpoints
        mockMvc.perform(get("/user/displayall")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Access Denied"));

        mockMvc.perform(delete("/user/delete/" + userId)
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Requirement 6.11: UserService -> AuctionService Integration and Circuit Breaker Fallback")
    void testUserWithAuctionsIntegrationAndFallback() throws Exception {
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

        // Now simulate AuctionService down -> CircuitBreaker fallback
        when(auctionServiceClient.getAuctionsByCreator(eq(saved.getId()), any()))
                .thenThrow(new RuntimeException("Connection refused"));

        mockMvc.perform(get("/user/display-with-auctions/" + saved.getId())
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceStatus").value("FALLBACK_AUCTION_SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.auctions").isEmpty());
    }
}
