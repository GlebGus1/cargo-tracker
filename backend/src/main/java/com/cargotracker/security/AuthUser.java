package com.cargotracker.security;

import com.cargotracker.entity.Role;

import java.io.Serializable;

/**
 * Principal аутентификации: всё, что нужно контроллерам и сервисам
 * для изоляции данных текущего пользователя. Пароль здесь не хранится.
 */
public record AuthUser(Long id, String username, Role role) implements Serializable {

    public String authority() {
        return "ROLE_" + role.name();
    }
}
