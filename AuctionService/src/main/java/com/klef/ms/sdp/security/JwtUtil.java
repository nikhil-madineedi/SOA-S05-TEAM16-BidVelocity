package com.klef.ms.sdp.security;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@Component
public class JwtUtil 
{
    @Value("${jwt.secret}")
    private String SECRET;

    @Value("${jwt.expiration}")
    private long expiration;

    public String extractUsername(String token)
    {
        return getClaims(token).getSubject();
    }

    public Long extractUserId(String token)
    {
        return getClaims(token).get("userId", Long.class);
    }

    public String extractRole(String token)
    {
        return getClaims(token).get("role", String.class);
    }

    public boolean validateToken(String token)
    {
        try
        {
            Claims claims = getClaims(token);
            return claims.getSubject() != null
                    && !claims.getExpiration().before(new Date());
        }
        catch (Exception e)
        {
            return false;
        }
    }

    public Claims getClaims(String token)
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