package com.klef.ms.sdp.security;

import java.util.Date;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;

@Component
public class JwtUtil
{
    @Value("${jwt.secret}")
    private String secret;

    public Long extractUserId(String token)
    {
        Object value = extractClaims(token).get("userId");
        if (value == null)
        {
            throw new IllegalArgumentException("User id is missing in token");
        }
        return Long.valueOf(value.toString());
    }

    public boolean validateToken(String token)
    {
        try
        {
            Claims claims = extractClaims(token);
            return claims.getExpiration() == null || claims.getExpiration().after(new Date());
        }
        catch (Exception e)
        {
            return false;
        }
    }

    private Claims extractClaims(String token)
    {
        return Jwts.parserBuilder()
                .setSigningKey(secret.getBytes())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }
}
