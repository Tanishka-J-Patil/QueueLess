package com.queueless.security;

import com.queueless.enums.Role;

public record AuthenticatedUser(
        Long userId,
        String email,
        String name,
        Role role
) {
}
