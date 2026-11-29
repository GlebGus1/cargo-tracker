package com.cargotracker.dto.auth;

import com.cargotracker.entity.Role;
import com.cargotracker.entity.User;

import java.time.Instant;

/** Наружу никогда не отдаём сущность User целиком — только безопасные поля. */
public record UserDto(
        Long id,
        String username,
        String email,
        Role role,
        Instant createdAt
) {

    public static UserDto from(User user) {
        return new UserDto(user.getId(), user.getUsername(), user.getEmail(),
                user.getRole(), user.getCreatedAt());
    }
}
