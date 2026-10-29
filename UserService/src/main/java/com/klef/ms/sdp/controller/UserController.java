package com.klef.ms.sdp.controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.klef.ms.sdp.dto.LoginRequest;
import com.klef.ms.sdp.dto.RegisterRequest;
import com.klef.ms.sdp.dto.UserResponse;
import com.klef.ms.sdp.dto.UserWithAuctionsResponse;
import com.klef.ms.sdp.service.UserService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@Validated
@RequestMapping("/user")
@CrossOrigin("*") 
@RequiredArgsConstructor
public class UserController {

    private final UserService service;


    @GetMapping("/")
    public String home() {
        return "User Service Project";
    }


    @GetMapping("/test")
    public String test() {
        return "Test API Call";
    }


    @PostMapping("/add")
    public ResponseEntity<UserResponse> saveUser(
            @Valid @RequestBody RegisterRequest request) {

        return new ResponseEntity<>(
                service.saveUser(request),
                HttpStatus.CREATED);
    }


    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("displayall")
    public ResponseEntity<List<UserResponse>> getAllUsers() {

        return ResponseEntity.ok(
                service.getAllUsers());
    }


    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping("display/{id}")
    public ResponseEntity<UserResponse> getUserById(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                service.getUserById(id));
    }

    @PreAuthorize("hasAnyRole('ADMIN','CUSTOMER')")
    @GetMapping({"/display-with-auctions/{id}", "/auctions/{id}"})
    public ResponseEntity<UserWithAuctionsResponse> getUserWithAuctions(
            @PathVariable Long id,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {

        return ResponseEntity.ok(
                service.getUserWithAuctions(id, authHeader));
    }


    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("update/{id}")
    public ResponseEntity<UserResponse> updateUser(
            @PathVariable Long id,
            @Valid @RequestBody RegisterRequest request) {

        return ResponseEntity.ok(
                service.updateUser(id, request));
    }


    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("delete/{id}")
    public ResponseEntity<String> deleteUser(
            @PathVariable Long id) {

        service.deleteUser(id);

        return ResponseEntity.ok(
                "User deleted successfully.");
    }


    @PostMapping("/login")
    public ResponseEntity<UserResponse> userlogin(
            @Valid @RequestBody LoginRequest request) {

        UserResponse response =
                service.userLogin(request);

        return ResponseEntity.ok(response);
    }
}