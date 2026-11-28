package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.klef.ms.sdp.dto.LoginRequest;
import com.klef.ms.sdp.dto.RegisterRequest;
import com.klef.ms.sdp.entity.Role;
import com.klef.ms.sdp.entity.User;
import com.klef.ms.sdp.repository.UserRepository;
import com.klef.ms.sdp.security.JwtUtil;

@SpringBootTest
@Transactional
class UserJwtSecurityTests {

    private MockMvc mockMvc;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @MockitoBean
    private AuctionServiceClient auctionServiceClient;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders
                .webAppContextSetup(webApplicationContext)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("UserService JWT: Registration, BCrypt, Login, Expiration (401), and Role Authorization (403/200)")
    void registrationLoginJwtAndRoleSecurity() throws Exception {
        RegisterRequest customerReq = RegisterRequest.builder()
                .name("Alice Smith")
                .email("alice@example.com")
                .password("SecurePass123!")
                .contact("9876543210")
                .role(Role.CUSTOMER)
                .build();

        mockMvc.perform(post("/user/add")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(customerReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.password").doesNotExist());

        User savedCustomer = userRepository.findByEmail("alice@example.com").orElseThrow();
        assertThat(savedCustomer.getPassword()).startsWith("$2a$");

        mockMvc.perform(post("/user/add")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(customerReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Email already registered"));

        MvcResult customerLogin = mockMvc.perform(post("/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("alice@example.com", "SecurePass123!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isString())
                .andReturn();

        String customerToken = JsonPath.read(customerLogin.getResponse().getContentAsString(), "$.token");
        assertThat(customerToken.split("\\.")).hasSize(3);
        assertThat(jwtUtil.extractUserId(customerToken)).isEqualTo(savedCustomer.getId());
        assertThat(jwtUtil.extractRole(customerToken)).isEqualTo("ROLE_CUSTOMER");

        mockMvc.perform(post("/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("alice@example.com", "WrongPass"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/user/displayall"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/user/displayall")
                        .header("Authorization", "Bearer eyJhbGciOiJIUzI1NiJ9.invalid.signature"))
                .andExpect(status().isUnauthorized());

        String expiredToken = jwtUtil.generateTokenWithExpiration(savedCustomer, -60_000L);
        mockMvc.perform(get("/user/display/" + savedCustomer.getId())
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("JWT token has expired"));

        mockMvc.perform(get("/user/display/" + savedCustomer.getId())
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/user/displayall")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        RegisterRequest adminReq = RegisterRequest.builder()
                .name("Admin User")
                .email("admin@example.com")
                .password("AdminPass123")
                .contact("9998887776")
                .role(Role.ADMIN)
                .build();

        mockMvc.perform(post("/user/add")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(adminReq)))
                .andExpect(status().isCreated());

        MvcResult adminLogin = mockMvc.perform(post("/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LoginRequest("admin@example.com", "AdminPass123"))))
                .andExpect(status().isOk())
                .andReturn();

        String adminToken = JsonPath.read(adminLogin.getResponse().getContentAsString(), "$.token");

        mockMvc.perform(get("/user/displayall")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(delete("/user/delete/" + savedCustomer.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }
}
