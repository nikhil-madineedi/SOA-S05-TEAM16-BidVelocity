package com.klef.ms.sdp.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

import com.klef.ms.sdp.dto.UserResponse;

@FeignClient(name = "user-service", url = "${user.service.url:}")
public interface UserServiceClient {

    @GetMapping("/user/display/{id}")
    UserResponse getUserById(
            @PathVariable("id") Long id,
            @RequestHeader(value = "Authorization", required = false) String token
    );
}
