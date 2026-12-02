package com.cargotracker.service.support;

import com.cargotracker.entity.Role;
import com.cargotracker.entity.User;
import com.cargotracker.entity.UserPlan;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Единственное место, где приложение решает, кто такой ADMIN.
 *
 * Правило жёсткое: ADMIN существует ровно один — учётка, чей email точно совпадает
 * со свойством {@code app.admin.email}. Роль не выдаётся «первому зарегистрированному»,
 * не редактируется руками в админ-панели и не берётся из запроса клиента:
 * её назначает только совпадение email (при старте приложения, при регистрации и при входе).
 *
 * Совпадение проверяем без учёта регистра: email в БД мы всегда храним в нижнем регистре.
 */
@Component
@Slf4j
public class AdminAccountPolicy {

    private final String adminEmail;

    public AdminAccountPolicy(@Value("${app.admin.email:}") String adminEmail) {
        this.adminEmail = normalize(adminEmail);
        if (this.adminEmail.isEmpty()) {
            log.warn("Свойство app.admin.email пустое: роль ADMIN не будет выдана никому");
        }
    }

    /** Email «главного» администратора из конфига (в нижнем регистре). */
    public String email() {
        return adminEmail;
    }

    public boolean matches(String email) {
        return !adminEmail.isEmpty() && email != null && adminEmail.equals(normalize(email));
    }

    /**
     * Повышаем учётку до ADMIN: бессрочный PRO (subscriptionEndsAt == null)
     * и снятую блокировку — иначе админ не смог бы зайти.
     */
    public void promote(User user) {
        user.setRole(Role.ADMIN);
        user.setPlan(UserPlan.PRO);
        user.setSubscriptionEndsAt(null);
        user.setBlocked(false);
    }

    /**
     * Понижаем «случайного» админа до USER.
     * Тариф при этом сбрасываем на FREE: бессрочный PRO принадлежит роли ADMIN,
     * иначе бывший админ сохранил бы права в обход ролей.
     */
    public void demote(User user) {
        user.setRole(Role.USER);
        user.setPlan(UserPlan.FREE);
        user.setSubscriptionEndsAt(null);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
