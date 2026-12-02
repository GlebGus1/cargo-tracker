package com.cargotracker.web;

import com.cargotracker.dto.admin.AdminUserDto;
import com.cargotracker.dto.admin.BlockRequest;
import com.cargotracker.dto.admin.GrantPlanRequest;
import com.cargotracker.security.AuthUser;
import com.cargotracker.service.AdminUserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * API админ-панели: список пользователей, выдача тарифов, блокировка.
 *
 * Доступ к /api/admin/** закрыт в SecurityConfig (`hasRole("ADMIN")`), поэтому
 * здесь нет дополнительных проверок роли. Роль через этот API не меняется —
 * ADMIN определяется совпадением email со свойством app.admin.email.
 */
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminUserService adminUserService;

    /** Таблица «Кто сколько партий создал и на каком тарифе». */
    @GetMapping
    public List<AdminUserDto> list() {
        return adminUserService.listUsers();
    }

    /** Кнопки «+30 дней PRO», «+90 дней PRO», «7 дней (Тест)», «Сбросить на FREE». */
    @PutMapping("/{userId}/plan")
    public AdminUserDto changePlan(@AuthenticationPrincipal AuthUser actor,
                                   @PathVariable Long userId,
                                   @Valid @RequestBody GrantPlanRequest request) {
        return adminUserService.changePlan(actor.id(), userId, request);
    }

    /** Кнопка «Блок / Разблок». */
    @PutMapping("/{userId}/blocked")
    public AdminUserDto setBlocked(@AuthenticationPrincipal AuthUser actor,
                                   @PathVariable Long userId,
                                   @Valid @RequestBody BlockRequest request) {
        return adminUserService.setBlocked(actor.id(), userId, request);
    }
}
