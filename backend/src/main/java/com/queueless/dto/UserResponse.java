package com.queueless.dto;

import com.queueless.entity.User;
import com.queueless.enums.Role;

public record UserResponse(
        Long id,
        String name,
        String email,
        Role role,
        boolean active,
        Long doctorId,
        Long patientId
) {
    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.isActive(), null, null);
    }

    public static UserResponse from(User user, Long doctorId, Long patientId) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole(), user.isActive(), doctorId, patientId);
    }
}
