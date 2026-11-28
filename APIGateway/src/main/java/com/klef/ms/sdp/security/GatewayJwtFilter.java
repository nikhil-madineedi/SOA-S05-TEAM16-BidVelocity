package com.klef.ms.sdp.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class GatewayJwtFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(GatewayJwtFilter.class);

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String path = request.getRequestURI();

        if ("OPTIONS".equalsIgnoreCase(request.getMethod()) || isPublicPath(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            sendError(response, 401, "Unauthorized",
                    "Authorization header is missing or invalid", path);
            return;
        }

        String token = header.substring(7).trim();
        if (token.isEmpty()) {
            sendError(response, 401, "Unauthorized", "Bearer token is empty", path);
            return;
        }

        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(getSigningKey())
                    .setAllowedClockSkewSeconds(5)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();

            if (claims.getExpiration() != null && claims.getExpiration().before(new Date())) {
                sendError(response, 401, "Unauthorized", "JWT token has expired", path);
                return;
            }

            log.debug("Gateway JWT validated for subject={} on path={}", claims.getSubject(), path);
        } catch (ExpiredJwtException ex) {
            log.warn("Gateway rejected expired JWT on {}: {}", path, ex.getMessage());
            sendError(response, 401, "Unauthorized", "JWT token has expired", path);
            return;
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("Gateway rejected invalid JWT on {}: {}", path, ex.getMessage());
            sendError(response, 401, "Unauthorized", "Invalid JWT token", path);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean isPublicPath(String path) {
        if (path == null) {
            return true;
        }
        return path.equals("/")
                || path.equals("/user/")
                || path.equals("/user/test")
                || path.equals("/user/add")
                || path.equals("/user/login")
                || path.equals("/auction/")
                || path.equals("/auction/test")
                || path.equals("/bid/")
                || path.equals("/bid/test")
                || path.startsWith("/auth/")
                || path.startsWith("/actuator/")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs");
    }

    private Key getSigningKey() {
        return Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    private void sendError(
            HttpServletResponse response,
            int status,
            String error,
            String message,
            String path) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        String safeMessage = message.replace("\"", "\\\"");
        String safePath = path != null ? path.replace("\"", "\\\"") : "";
        response.getWriter().write(
                "{\"status\":" + status
                        + ",\"error\":\"" + error + "\""
                        + ",\"message\":\"" + safeMessage + "\""
                        + ",\"source\":\"API-Gateway\""
                        + ",\"path\":\"" + safePath + "\"}");
    }
}
