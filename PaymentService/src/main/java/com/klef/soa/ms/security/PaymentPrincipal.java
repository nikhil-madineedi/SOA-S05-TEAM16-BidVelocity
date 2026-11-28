package com.klef.soa.ms.security;

import java.security.Principal;

public record PaymentPrincipal(Long userId, String username) implements Principal {
    @Override
    public String getName() {
        return username;
    }
}
