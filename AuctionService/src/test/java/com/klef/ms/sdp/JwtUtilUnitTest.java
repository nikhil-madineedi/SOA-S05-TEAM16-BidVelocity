package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.klef.ms.sdp.security.JwtUtil;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

class JwtUtilUnitTest {

    private static final String TEST_SECRET = "BidVelocity-Auction-Unit-Test-Secret-Key-At-Least-32-Chars";
    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "SECRET", TEST_SECRET);
        ReflectionTestUtils.setField(jwtUtil, "expiration", 600_000L);
    }

    private String buildToken(String subject, Long userId, String role, long offsetMs) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .setSubject(subject)
                .claim("userId", userId)
                .claim("role", role)
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + offsetMs))
                .signWith(Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256)
                .compact();
    }

    @Test
    @DisplayName("Unit: Extracts username, userId, and role from valid JWT")
    void extractClaimsFromValidToken() {
        String token = buildToken("seller@example.com", 77L, "ROLE_CUSTOMER", 300_000L);

        assertThat(jwtUtil.validateToken(token)).isTrue();
        assertThat(jwtUtil.extractUsername(token)).isEqualTo("seller@example.com");
        assertThat(jwtUtil.extractUserId(token)).isEqualTo(77L);
        assertThat(jwtUtil.extractRole(token)).isEqualTo("ROLE_CUSTOMER");
    }

    @Test
    @DisplayName("Unit: Rejects expired JWT and throws ExpiredJwtException from getClaims")
    void rejectExpiredToken() {
        String expired = buildToken("seller@example.com", 77L, "ROLE_CUSTOMER", -60_000L);

        assertThat(jwtUtil.validateToken(expired)).isFalse();
        assertThatThrownBy(() -> jwtUtil.getClaims(expired))
                .isInstanceOf(ExpiredJwtException.class);
    }
}
