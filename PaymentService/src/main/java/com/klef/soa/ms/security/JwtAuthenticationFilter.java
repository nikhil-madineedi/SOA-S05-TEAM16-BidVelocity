package com.klef.soa.ms.security;

import java.io.IOException;
import java.util.Collections;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String servletPath = request.getServletPath();
        String requestUri = request.getRequestURI();
        String path = (servletPath != null && !servletPath.isEmpty()) ? servletPath : requestUri;

        boolean isPublicEndpoint = (path != null && (
                path.startsWith("/auth/")
                || path.equals("/swagger-ui.html")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs")
                || path.equals("/error")
                || path.equals("/actuator/health")
                || path.equals("/actuator/info")
        )) || (requestUri != null && (
                requestUri.startsWith("/auth/")
                || requestUri.equals("/swagger-ui.html")
                || requestUri.startsWith("/swagger-ui")
                || requestUri.startsWith("/v3/api-docs")
                || requestUri.equals("/error")
                || requestUri.equals("/actuator/health")
                || requestUri.equals("/actuator/info")
        ));

        if (isPublicEndpoint) {
            filterChain.doFilter(request, response);
            return;
        }

        String authorizationHeader = request.getHeader("Authorization");

        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            sendErrorResponse(response, 401, "Authorization header is missing or invalid", path);
            return;
        }

        String token = authorizationHeader.substring(7).trim();
        if (token.isEmpty()) {
            sendErrorResponse(response, 401, "Bearer token is empty", path);
            return;
        }

        try {
            Claims claims = jwtService.parseClaims(token);
            String username = claims.getSubject();
            String role = claims.get("role", String.class);
            Object userIdObj = claims.get("userId");
            Long userId = userIdObj instanceof Number num ? num.longValue() : null;

            if (username == null || username.isBlank()) {
                sendErrorResponse(response, 401, "Invalid JWT subject", path);
                return;
            }

            String authority = (role != null && !role.isBlank()) ? role : "ROLE_CUSTOMER";
            if (!authority.startsWith("ROLE_")) {
                authority = "ROLE_" + authority;
            }

            if (SecurityContextHolder.getContext().getAuthentication() == null) {
                PaymentPrincipal principal = new PaymentPrincipal(userId, username);
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                principal,
                                null,
                                Collections.singletonList(new SimpleGrantedAuthority(authority)));

                authentication.setDetails(
                        new WebAuthenticationDetailsSource().buildDetails(request));

                SecurityContextHolder.getContext().setAuthentication(authentication);
                log.debug("JWT validated in PaymentService for {} (userId={}) with role {}", username, userId, authority);
            }
        } catch (ExpiredJwtException ex) {
            log.warn("Expired JWT in PaymentService on {}: {}", path, ex.getMessage());
            sendErrorResponse(response, 401, "JWT token has expired", path);
            return;
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("Invalid JWT in PaymentService on {}: {}", path, ex.getMessage());
            sendErrorResponse(response, 401, "Invalid JWT token", path);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void sendErrorResponse(
            HttpServletResponse response,
            int status,
            String message,
            String path) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        String safeMessage = message.replace("\"", "\\\"");
        String safePath = path != null ? path.replace("\"", "\\\"") : "";
        String jsonResponse = "{\"status\":" + status
                + ",\"error\":\"Unauthorized\""
                + ",\"message\":\"" + safeMessage + "\""
                + ",\"path\":\"" + safePath + "\"}";

        response.getWriter().write(jsonResponse);
    }
}
