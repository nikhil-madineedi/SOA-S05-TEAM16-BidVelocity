package com.klef.ms.sdp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.util.ReflectionTestUtils;

import com.klef.ms.sdp.entity.Role;
import com.klef.ms.sdp.entity.User;
import com.klef.ms.sdp.security.JwtUtil;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.security.SignatureException;

class JwtUtilUnitTest {

    private JwtUtil jwtUtil;
    private User sampleUser;
    private UserDetails userDetails;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "SECRET", "BidVelocity-Unit-Test-Secret-Key-Must-Be-At-Least-32-Chars");
        ReflectionTestUtils.setField(jwtUtil, "expiration", 600_000L);

        sampleUser = User.builder()
                .id(42L)
                .name("Test User")
                .email("test@bidvelocity.com")
                .contact("9876543210")
                .password("encoded")
                .role(Role.ADMIN)
                .build();

        userDetails = org.springframework.security.core.userdetails.User
                .withUsername("test@bidvelocity.com")
                .password("encoded")
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                .build();
    }

    @Test
    @DisplayName("Unit: Generates valid JWT containing subject, userId, and role claims")
    void generateAndValidateToken() {
        String token = jwtUtil.generateToken(sampleUser);

        assertThat(token).isNotBlank();
        assertThat(jwtUtil.extractUsername(token)).isEqualTo("test@bidvelocity.com");
        assertThat(jwtUtil.extractUserId(token)).isEqualTo(42L);
        assertThat(jwtUtil.extractRole(token)).isEqualTo("ROLE_ADMIN");
        assertThat(jwtUtil.validateToken(token, userDetails)).isTrue();
    }

    @Test
    @DisplayName("Unit: Expired JWT throws ExpiredJwtException")
    void expiredTokenThrowsExpiredJwtException() {
        String expiredToken = jwtUtil.generateTokenWithExpiration(sampleUser, -60_000L);

        assertThatThrownBy(() -> jwtUtil.extractUsername(expiredToken))
                .isInstanceOf(ExpiredJwtException.class);
    }

    @Test
    @DisplayName("Unit: Tampered JWT signature throws SignatureException")
    void tamperedTokenThrowsSignatureException() {
        String token = jwtUtil.generateToken(sampleUser);
        String[] parts = token.split("\\.");
        String tampered = parts[0] + "." + parts[1] + ".invalidsignaturepart";

        assertThatThrownBy(() -> jwtUtil.extractUsername(tampered))
                .isInstanceOf(SignatureException.class);
    }
}
