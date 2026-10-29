package com.klef.ms.sdp.service;

import java.util.List;

import org.springframework.security.core.userdetails.UserDetails;

import com.klef.ms.sdp.dto.LoginRequest;
import com.klef.ms.sdp.dto.RegisterRequest;
import com.klef.ms.sdp.dto.UserResponse;
import com.klef.ms.sdp.dto.UserWithAuctionsResponse;

public interface UserService {

    UserResponse saveUser(RegisterRequest request);

    List<UserResponse> getAllUsers();

    UserResponse getUserById(Long id);

    UserResponse updateUser(Long id, RegisterRequest request);

    void deleteUser(Long id);

    UserResponse userLogin(LoginRequest request);

    UserDetails loadUserByUsername(String username);

    UserWithAuctionsResponse getUserWithAuctions(Long id, String authHeader);
}