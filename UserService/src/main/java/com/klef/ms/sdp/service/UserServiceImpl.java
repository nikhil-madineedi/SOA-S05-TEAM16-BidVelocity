package com.klef.ms.sdp.service;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.klef.ms.sdp.dto.LoginRequest;
import com.klef.ms.sdp.dto.RegisterRequest;
import com.klef.ms.sdp.dto.UserResponse;
import com.klef.ms.sdp.entity.Role;
import com.klef.ms.sdp.entity.User;
import com.klef.ms.sdp.exception.ResourceNotFoundException;
import com.klef.ms.sdp.exception.UnauthorizedException;
import com.klef.ms.sdp.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository repository;

    private final PasswordEncoder passwordEncoder;


    // =========================
    // REGISTER USER
    // =========================

    @Override
    public UserResponse saveUser(RegisterRequest request) {

        try {

            if (repository.existsByEmail(request.getEmail())) {

                throw new IllegalArgumentException(
                        "Email already registered");
            }

            User user = User.builder()
                    .name(request.getName())
                    .email(request.getEmail())
                    .password(
                            passwordEncoder.encode(
                                    request.getPassword()))
                    .contact(request.getContact())
                    .role(Role.CUSTOMER)
                    .build();

            User savedUser = repository.save(user);

            return mapToResponse(savedUser);

        } catch (IllegalArgumentException e) {

            throw e;

        } catch (Exception e) {

            throw new RuntimeException(
                    "Error while saving user: " + e.getMessage());
        }
    }


    // =========================
    // GET ALL USERS
    // =========================

    @Override
    public List<UserResponse> getAllUsers() {

        try {

            return repository.findAll()
                    .stream()
                    .map(this::mapToResponse)
                    .collect(Collectors.toList());

        } catch (Exception e) {

            throw new RuntimeException(
                    "Error while fetching users: " + e.getMessage());
        }
    }


    // =========================
    // GET USER BY ID
    // =========================

    @Override
    public UserResponse getUserById(Long id) {

        try {

            User user = repository.findById(id)
                    .orElse(null);

            if (user == null) {

                throw new ResourceNotFoundException(
                        "User not found with id: " + id);
            }

            return mapToResponse(user);

        } catch (ResourceNotFoundException e) {

            throw e;

        } catch (Exception e) {

            throw new RuntimeException(
                    "Error while fetching user: "
                            + e.getMessage());
        }
    }


    // =========================
    // UPDATE USER
    // =========================

    @Override
    public UserResponse updateUser(
            Long id,
            RegisterRequest request) {

        try {

            User user = repository.findById(id)
                    .orElse(null);

            if (user == null) {

                throw new ResourceNotFoundException(
                        "User not found with id: " + id);
            }

            user.setName(request.getName());
            user.setEmail(request.getEmail());
            user.setContact(request.getContact());

            if (request.getPassword() != null
                    && !request.getPassword().isBlank()) {

                user.setPassword(
                        passwordEncoder.encode(
                                request.getPassword()));
            }

            User updatedUser = repository.save(user);

            return mapToResponse(updatedUser);

        } catch (ResourceNotFoundException e) {

            throw e;

        } catch (Exception e) {

            throw new RuntimeException(
                    "Error while updating user: "
                            + e.getMessage());
        }
    }


    // =========================
    // DELETE USER
    // =========================

    @Override
    public void deleteUser(Long id) {

        try {

            User user = repository.findById(id)
                    .orElse(null);

            if (user == null) {

                throw new ResourceNotFoundException(
                        "User not found with id: " + id);
            }

            repository.delete(user);

        } catch (ResourceNotFoundException e) {

            throw e;

        } catch (Exception e) {

            throw new RuntimeException(
                    "Error while deleting user: "
                            + e.getMessage());
        }
    }


    // =========================
    // LOGIN
    // =========================

    @Override
    public UserResponse userLogin(LoginRequest request) {

        try {

            User user = repository
                    .findByEmail(request.getEmail())
                    .orElse(null);

            if (user == null) {

                throw new UnauthorizedException(
                        "Invalid Email or Password");
            }

            if (!passwordEncoder.matches(
                    request.getPassword(),
                    user.getPassword())) {

                throw new UnauthorizedException(
                        "Invalid Email or Password");
            }

            return mapToResponse(user);

        } catch (UnauthorizedException e) {

            throw e;

        } catch (Exception e) {

            throw new RuntimeException(
                    "Error while logging in: "
                            + e.getMessage());
        }
    }


    // =========================
    // LOAD USER BY EMAIL
    // =========================

    @Override
    public UserDetails loadUserByUsername(String username) {

        try {

            User user = repository
                    .findByEmail(username)
                    .orElseThrow(() ->
                            new UsernameNotFoundException(
                                    "User not found with email: "
                                            + username));

            return org.springframework.security.core.userdetails.User
                    .withUsername(user.getEmail())
                    .password(user.getPassword())
                    .authorities(
                            new SimpleGrantedAuthority(
                                    "ROLE_" +
                                    user.getRole().name()))
                    .build();

        } catch (UsernameNotFoundException e) {

            throw e;

        } catch (Exception e) {

            throw new RuntimeException(
                    "Error while loading user: "
                            + e.getMessage());
        }
    }


    // =========================
    // MAP USER → RESPONSE
    // =========================

    private UserResponse mapToResponse(User user) {

        return UserResponse.builder()
                .id(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .contact(user.getContact())
                .role(user.getRole().name())
                .build();
    }
}