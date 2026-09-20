package com.klef.ms.sdp.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.klef.ms.sdp.security.JwtUtil;

@RestController
@RequestMapping("/test-auth")
public class TestAuthController
{
    @Autowired
    private JwtUtil jwtUtil;

    @GetMapping("/token")
    public String generateToken(@RequestParam Long userId)
    {
        return jwtUtil.generateToken(userId);
    }
}