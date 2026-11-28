package com.klef.ms.sdp.security;

import java.io.IOException;
import java.util.Collections;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class JwtFilter extends OncePerRequestFilter
{
    @Autowired
    private JwtUtil jwtUtil;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain)
            throws ServletException, IOException
    {
        String servletPath = request.getServletPath();
        String requestUri = request.getRequestURI();
        String path = (servletPath != null && !servletPath.isEmpty()) ? servletPath : requestUri;

        boolean isPublicEndpoint = (path != null && (
                path.equals("/auction/")
                || path.equals("/auction/test")
                || path.equals("/actuator/health")
                || path.equals("/actuator/info")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs")
        )) || (requestUri != null && (
                requestUri.equals("/auction/")
                || requestUri.equals("/auction/test")
                || requestUri.equals("/actuator/health")
                || requestUri.equals("/actuator/info")
                || requestUri.startsWith("/swagger-ui")
                || requestUri.startsWith("/v3/api-docs")
        ));

        if (isPublicEndpoint)
        {
            chain.doFilter(request, response);
            return;
        }

        String header = request.getHeader("Authorization");

        if (header == null || !header.startsWith("Bearer "))
        {
            sendErrorResponse(
                    response,
                    401,
                    "Authorization header is missing or invalid",
                    path
            );
            return;
        }

        String token = header.substring(7).trim();
        if (token.isEmpty())
        {
            sendErrorResponse(response, 401, "Bearer token is empty", path);
            return;
        }

        try
        {
            Claims claims = jwtUtil.getClaims(token);

            String username = claims.getSubject();
            String role = claims.get("role", String.class);

            if (username == null || username.isBlank())
            {
                sendErrorResponse(response, 401, "Invalid JWT subject", path);
                return;
            }

            String authority = (role != null && !role.isBlank()) ? role : "ROLE_CUSTOMER";
            if (!authority.startsWith("ROLE_"))
            {
                authority = "ROLE_" + authority;
            }

            UsernamePasswordAuthenticationToken authToken =
                    new UsernamePasswordAuthenticationToken(
                            username,
                            null,
                            Collections.singletonList(new SimpleGrantedAuthority(authority))
                    );

            SecurityContextHolder.getContext().setAuthentication(authToken);
            log.debug("JWT validated in AuctionService for {} with role {}", username, authority);
        }
        catch (ExpiredJwtException e)
        {
            log.warn("Expired JWT in AuctionService on {}: {}", path, e.getMessage());
            sendErrorResponse(response, 401, "JWT token has expired", path);
            return;
        }
        catch (JwtException | IllegalArgumentException e)
        {
            log.warn("Invalid JWT in AuctionService on {}: {}", path, e.getMessage());
            sendErrorResponse(response, 401, "Invalid JWT token", path);
            return;
        }

        chain.doFilter(request, response);
    }

    private void sendErrorResponse(
            HttpServletResponse response,
            int status,
            String message,
            String path)
            throws IOException
    {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        String safeMessage = message.replace("\"", "\\\"");
        String safePath = path != null ? path.replace("\"", "\\\"") : "";
        String jsonResponse =
                "{\"status\":" + status
                + ",\"error\":\"Unauthorized\""
                + ",\"message\":\"" + safeMessage + "\""
                + ",\"path\":\"" + safePath + "\"}";

        response.getWriter().write(jsonResponse);
    }
}