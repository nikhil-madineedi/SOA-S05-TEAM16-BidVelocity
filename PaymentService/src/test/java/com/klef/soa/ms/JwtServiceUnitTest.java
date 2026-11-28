package com.klef.soa.ms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.klef.soa.ms.security.JwtService;

import io.jsonwebtoken.ExpiredJwtException;

class JwtServiceUnitTest {

    private static final String TEST_SECRET = "BidVelocity-Payment-Unit-Test-Secret-Key-Must-Be-32-Chars";
    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(TEST_SECRET, 600_000L);
    }

    @Test
    @DisplayName("Unit: Generates and validates JWT with userId and role claims")
    void generateAndValidateToken() {
        String token = jwtService.generateToken("winner@example.com", 44L, "ROLE_ADMIN");

        assertThat(jwtService.isTokenValid(token)).isTrue();
        assertThat(jwtService.extractUsername(token)).isEqualTo("winner@example.com");
        assertThat(jwtService.extractUserId(token)).isEqualTo(44L);
        assertThat(jwtService.extractRole(token)).isEqualTo("ROLE_ADMIN");
    }

    @Test
    @DisplayName("Unit: Expired JWT fails validation and throws ExpiredJwtException")
    void expiredTokenRejected() {
        String expired = jwtService.generateTokenWithExpiration("winner@example.com", 44L, "ROLE_CUSTOMER", -60_000L);

        assertThat(jwtService.isTokenValid(expired)).isFalse();
        assertThatThrownBy(() -> jwtService.parseClaims(expired))
                .isInstanceOf(ExpiredJwtException.class);
    }
}
