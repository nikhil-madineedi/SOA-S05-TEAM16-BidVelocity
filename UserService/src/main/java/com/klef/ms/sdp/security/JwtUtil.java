package com.klef.ms.sdp.security;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import com.klef.ms.sdp.entity.User;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

@Component
public class JwtUtil 
{
    @Value("${jwt.secret}")
    private String SECRET;

    @Value("${jwt.expiration}")
    private long expiration;

    public String generateToken(User user) 
    {
        return generateTokenWithExpiration(user, expiration);
    }

    public String generateTokenWithExpiration(User user, long customExpirationMs)
    {
        String role = "ROLE_" + user.getRole().name();
        long now = System.currentTimeMillis();

        return Jwts.builder()
                .setSubject(user.getEmail())
                .claim("userId", user.getId())
                .claim("role", role)
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + customExpirationMs))
                .setId(UUID.randomUUID().toString())
                .signWith(
                        getSigningKey(),
                        SignatureAlgorithm.HS256
                )
                .compact();
    }

    public String extractUsername(String token) 
    {
        return getClaims(token).getSubject();
    }

    public Long extractUserId(String token)
    {
        return getClaims(token)
                .get("userId", Long.class);
    }

    public String extractRole(String token)
    {
        return getClaims(token)
                .get("role", String.class);
    }

    public boolean validateToken(
            String token,
            UserDetails userDetails) 
    {
        String username = extractUsername(token);

        return username != null
                && username.equals(userDetails.getUsername())
                && !isTokenExpired(token);
    }

    public boolean isTokenExpired(String token) 
    {
        return getClaims(token)
                .getExpiration()
                .before(new Date());
    }

    public Claims getClaimsFromToken(String token)
    {
        return getClaims(token);
    }

    private Claims getClaims(String token) 
    {
        return Jwts.parserBuilder()
                .setSigningKey(getSigningKey())
                .setAllowedClockSkewSeconds(5)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    private Key getSigningKey() 
    {
        return Keys.hmacShaKeyFor(
                SECRET.getBytes(StandardCharsets.UTF_8)
        );
    }
}