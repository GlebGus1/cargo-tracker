package com.cargotracker.config;

import com.cargotracker.entity.Role;
import com.cargotracker.entity.User;
import com.cargotracker.repository.UserRepository;
import com.cargotracker.service.support.AdminAccountPolicy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Единственный «источник прав» в системе: при старте приложения сверяем роли с конфигом.
 *
 * Правила (см. также {@link AdminAccountPolicy}):
 * <ul>
 *   <li>ADMIN — только пользователь, чей email совпадает с {@code app.admin.email};
 *       у него бессрочный PRO;</li>
 *   <li>все остальные пользователи в базе — USER (если кто-то стал ADMIN «руками»
 *       в обход конфига, при следующем старте понижаем);</li>
 *   <li>никто не получает ADMIN автоматически за то, что он первый зарегистрировался:
 *       учётку администратора мы не создаём и не заводим общего пароля.</li>
 * </ul>
 *
 * Чтобы стать администратором на чистой базе, зарегистрируйтесь с email из
 * {@code app.admin.email} — при регистрации и при входе роль проставится сама.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class AdminRoleInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final AdminAccountPolicy adminPolicy;

    @Override
    @Transactional
    public void run(String... args) {
        enforceAdminRole();
        demoteOtherAdmins();
    }

    private void enforceAdminRole() {
        if (adminPolicy.email().isEmpty()) {
            log.warn("app.admin.email не задан — в системе не будет администратора");
            return;
        }
        User admin = userRepository.findByEmail(adminPolicy.email()).orElse(null);
        if (admin == null) {
            log.info("Пользователя с email '{}' нет. Зарегистрируйтесь с этим адресом, "
                    + "чтобы получить роль ADMIN.", adminPolicy.email());
            return;
        }
        if (admin.isAdmin() && admin.getPlan() == com.cargotracker.entity.UserPlan.PRO
                && admin.getSubscriptionEndsAt() == null && !admin.isBlocked()) {
            return;
        }
        adminPolicy.promote(admin);
        userRepository.save(admin);
        log.info("Пользователю id={} ({}) выданы роль ADMIN и бессрочный PRO",
                admin.getId(), admin.getEmail());
    }

    private void demoteOtherAdmins() {
        List<User> admins = userRepository.findAllByRole(Role.ADMIN);
        for (User user : admins) {
            if (adminPolicy.matches(user.getEmail())) {
                continue;
            }
            adminPolicy.demote(user);
            userRepository.save(user);
            log.warn("Пользователь id={} ({}) больше не ADMIN: роль выдаётся только совпадением "
                    + "email со свойством app.admin.email", user.getId(), user.getEmail());
        }
    }
}
