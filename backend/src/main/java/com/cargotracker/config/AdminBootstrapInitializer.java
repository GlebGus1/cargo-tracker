package com.cargotracker.config;

import com.cargotracker.entity.Role;
import com.cargotracker.entity.User;
import com.cargotracker.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import org.springframework.transaction.annotation.Transactional;

/**
 * При первом запуске создаём учётку ADMIN, если пользователей нет —
 * иначе демо невозможно открыть: админ нужен для управления ролями.
 * В бою отключите свойством app.admin.bootstrap-enabled=false.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AdminBootstrapInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.bootstrap-enabled}")
    private boolean enabled;

    @Value("${app.admin.username}")
    private String adminUsername;

    @Value("${app.admin.email}")
    private String adminEmail;

    @Value("${app.admin.password}")
    private String adminPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        if (userRepository.count() > 0 || userRepository.existsByUsername(adminUsername)) {
            return;
        }
        userRepository.save(User.builder()
                .username(adminUsername)
                .email(adminEmail.toLowerCase())
                .password(passwordEncoder.encode(adminPassword))
                .role(Role.ADMIN)
                .build());
        log.info("Создан администратор '{}' (пароль из application.properties)", adminUsername);
    }
}
