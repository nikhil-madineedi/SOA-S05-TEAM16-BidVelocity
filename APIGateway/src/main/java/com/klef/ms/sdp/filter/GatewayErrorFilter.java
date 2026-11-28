package com.klef.ms.sdp.filter;

import java.io.IOException;
import java.net.ConnectException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GatewayErrorFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(GatewayErrorFilter.class);

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        try {
            filterChain.doFilter(request, response);
        } catch (Throwable ex) {
            if (response.isCommitted()) {
                throw ex;
            }
            Throwable root = unwrapRootCause(ex);
            String path = request.getRequestURI();

            if (root instanceof NoResourceFoundException) {
                writeJsonError(response, 404, "Not Found",
                        "No gateway route matched path: " + path, path);
                return;
            }

            if (root instanceof ConnectException
                    || root instanceof ResourceAccessException
                    || (root.getMessage() != null && root.getMessage().contains("No instances available"))) {
                log.warn("Downstream service unavailable on {}: {}", path, root.getMessage());
                writeJsonError(response, 503, "Service Unavailable",
                        "Downstream microservice is currently unavailable. Please verify service registration in Eureka and try again.",
                        path);
                return;
            }

            log.error("Unhandled gateway routing error on {}: {}", path, root.getMessage(), ex);
            writeJsonError(response, 502, "Bad Gateway",
                    "Gateway error while routing request: " + root.getMessage(), path);
        }
    }

    private Throwable unwrapRootCause(Throwable ex) {
        Throwable current = ex;
        while (current.getCause() != null && current.getCause() != current) {
            if (current instanceof ConnectException || current instanceof ResourceAccessException) {
                return current;
            }
            current = current.getCause();
        }
        return current;
    }

    private void writeJsonError(
            HttpServletResponse response,
            int status,
            String error,
            String message,
            String path) throws IOException {
        response.resetBuffer();
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        String safeMessage = message != null ? message.replace("\"", "\\\"") : "Gateway error";
        String safePath = path != null ? path.replace("\"", "\\\"") : "";
        response.getWriter().write(
                "{\"status\":" + status
                        + ",\"error\":\"" + error + "\""
                        + ",\"message\":\"" + safeMessage + "\""
                        + ",\"source\":\"API-Gateway\""
                        + ",\"path\":\"" + safePath + "\"}");
    }
}
