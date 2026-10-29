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
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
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
        String path = request.getServletPath();

        boolean isPublicEndpoint =
                path.equals("/auction/")
                || path.equals("/auction/test")
                || path.startsWith("/auction/close")
                || path.equals("/actuator/health")
                || path.equals("/actuator/info")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs");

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
                    "Authorization header is missing or invalid"
            );
            return;
        }

        String token = header.substring(7).trim();

        try
        {
            Claims claims = jwtUtil.getClaims(token);

            String username = claims.getSubject();

            String role = claims.get(
                    "role",
                    String.class
            );

            if (!jwtUtil.validateToken(token))
            {
                sendErrorResponse(
                        response,
                        401,
                        "Invalid or expired token"
                );
                return;
            }

            UsernamePasswordAuthenticationToken authToken =
                    new UsernamePasswordAuthenticationToken(
                            username,
                            null,
                            Collections.singletonList(
                                    new SimpleGrantedAuthority(
                                            role != null
                                                    ? role
                                                    : "ROLE_USER"
                                    )
                            )
                    );

            SecurityContextHolder
                    .getContext()
                    .setAuthentication(authToken);

        }
        catch (Exception e)
        {
            sendErrorResponse(
                    response,
                    401,
                    "Invalid token"
            );
            return;
        }

        chain.doFilter(request, response);
    }

    private void sendErrorResponse(
            HttpServletResponse response,
            int status,
            String message)
            throws IOException
    {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        String jsonResponse =
                "{\"error\":\"Unauthorized\",\"message\":\""
                + message
                + "\"}";

        response.getWriter().write(jsonResponse);
    }
}