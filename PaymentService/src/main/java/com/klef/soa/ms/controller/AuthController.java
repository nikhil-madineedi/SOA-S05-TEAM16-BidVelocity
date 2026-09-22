package com.klef.soa.ms.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.klef.soa.ms.security.JwtService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "JWT authentication APIs")
public class AuthController {

    private final JwtService jwtService;

    @Operation(summary = "Generate JWT token")
    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> login(@RequestBody LoginRequest request) {

        // Demo login for this standalone PaymentService.
        // In the complete project, the separate Auth Service should authenticate
        // the user and issue the JWT.
        if (request.username() == null || request.username().isBlank()
                || request.password() == null || request.password().isBlank()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "Username and password are required"));
        }

        String token = jwtService.generateToken(request.username());

        return ResponseEntity.ok(Map.of(
                "message", "Login successful",
                "username", request.username(),
                "token", token
        ));
    }

    public record LoginRequest(String username, String password) {
    }
}
