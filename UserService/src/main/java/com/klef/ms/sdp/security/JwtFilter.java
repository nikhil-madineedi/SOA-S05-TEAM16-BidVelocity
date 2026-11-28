package com.klef.ms.sdp.security;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.klef.ms.sdp.service.UserService;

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

    @Autowired
    private UserService service;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain)
            throws ServletException, IOException {

        String servletPath = request.getServletPath();
        String requestUri = request.getRequestURI();
        String path = (servletPath != null && !servletPath.isEmpty()) ? servletPath : requestUri;

        boolean isPublicEndpoint = (path != null && (
                path.equals("/user/")
                || path.equals("/user/test")
                || path.equals("/user/login")
                || path.equals("/user/add")
                || path.equals("/actuator/health")
                || path.equals("/actuator/info")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs")
        )) || (requestUri != null && (
                requestUri.equals("/user/")
                || requestUri.equals("/user/test")
                || requestUri.equals("/user/login")
                || requestUri.equals("/user/add")
                || requestUri.equals("/actuator/health")
                || requestUri.equals("/actuator/info")
                || requestUri.startsWith("/swagger-ui")
                || requestUri.startsWith("/v3/api-docs")
        ));

        if (isPublicEndpoint) {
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
        if (token.isEmpty()) {
            sendErrorResponse(response, 401, "Bearer token is empty", path);
            return;
        }

        try {
            String username = jwtUtil.extractUsername(token);

            if (SecurityContextHolder.getContext().getAuthentication() == null) {
                UserDetails userDetails = service.loadUserByUsername(username);

                if (userDetails != null && jwtUtil.validateToken(token, userDetails)) {
                    UsernamePasswordAuthenticationToken authToken =
                            new UsernamePasswordAuthenticationToken(
                                    userDetails,
                                    null,
                                    userDetails.getAuthorities()
                            );

                    authToken.setDetails(
                            new WebAuthenticationDetailsSource().buildDetails(request)
                    );

                    SecurityContextHolder.getContext().setAuthentication(authToken);
                    log.debug("JWT validation successful for user: {}", username);
                } else {
                    sendErrorResponse(response, 401, "Invalid or expired token", path);
                    return;
                }
            }
        } catch (ExpiredJwtException e) {
            log.warn("Expired JWT token on path {}: {}", path, e.getMessage());
            sendErrorResponse(response, 401, "JWT token has expired", path);
            return;
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Invalid JWT token on path {}: {}", path, e.getMessage());
            sendErrorResponse(response, 401, "Invalid JWT token", path);
            return;
        } catch (Exception e) {
            log.warn("Authentication failed on path {}: {}", path, e.getMessage());
            sendErrorResponse(response, 401, "Invalid token", path);
            return;
        }

        chain.doFilter(request, response);
    }

    private void sendErrorResponse(
            HttpServletResponse response,
            int status,
            String message,
            String path)
            throws IOException {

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