package com.klef.ms.sdp.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import com.klef.ms.sdp.entity.Role;

@Getter
@Setter
@ToString(exclude = "password")
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterRequest {
	
	

    @NotBlank(message = "Name is required")
    private String name;

    @Email(message = "Invalid Email")
    @NotBlank(message = "Email is required")
    private String email;

    @NotBlank(message = "Password is required")
    private String password;
    

    @NotBlank(message = "Contact is required")
    @Pattern(
        regexp = "^[6-9]\\d{9}$",
        message = "Invalid Contact Number"
    )
    private String contact;
    
    
    private Role role;
    
    
}