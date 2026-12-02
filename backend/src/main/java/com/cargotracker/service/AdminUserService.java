package com.cargotracker.service;

import com.cargotracker.dto.admin.AdminUserDto;
import com.cargotracker.dto.admin.BlockRequest;
import com.cargotracker.dto.admin.GrantPlanRequest;
import com.cargotracker.dto.auth.UserDto;
import com.cargotracker.entity.User;
import com.cargotracker.entity.UserPlan;
import com.cargotracker.exception.BusinessRuleException;
import com.cargotracker.exception.NotFoundException;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.repository.UserRepository;
import com.cargotracker.repository.projection.UserBatchCount;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Админ-панель: выдача тарифов и блокировки.
 *
 * Чего здесь НЕТ: смены ролей. Роль ADMIN нельзя ни выдать, ни снять —
 * она привязана к email из {@code app.admin.email} (см. {@code AdminAccountPolicy}
 * и {@code AdminRoleInitializer}). Это страховка от случайной «саморазборки»:
 * админ не может выгнать сам себя из системы, а клиент не может попросить права.
 *
 * Все сроки считаются в UTC — та же зона, что и у колонок дат в БД.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdminUserService {

    private final UserRepository userRepository;
    private final PurchaseBatchRepository purchaseBatchRepository;

    /** Таблица пользователей + количество партий у каждого (один GROUP BY вместо N запросов). */
    @Transactional(readOnly = true)
    public List<AdminUserDto> listUsers() {
        Map<Long, Long> batchesByUser = new HashMap<>();
        for (UserBatchCount row : purchaseBatchRepository.readBatchesCountByUser()) {
            batchesByUser.put(row.getUserId(), row.getBatchesCount());
        }
        return userRepository.findAllByOrderByCreatedAtDescUsernameAsc().stream()
                .map(user -> new AdminUserDto(UserDto.from(user),
                        batchesByUser.getOrDefault(user.getId(), 0L)))
                .toList();
    }

    /** Выдача PRO / PRO_TRIAL (с продлением остатка или от текущего момента) и сброс на FREE. */
    @Transactional
    public AdminUserDto changePlan(Long actorId, Long userId, GrantPlanRequest request) {
        User target = requireModifiableUser(actorId, userId);
        UserPlan plan = request.plan();

        if (plan == UserPlan.FREE) {
            target.setPlan(UserPlan.FREE);
            target.setSubscriptionEndsAt(null);
        } else {
            if (request.days() == null) {
                throw new BusinessRuleException("Для тарифа " + plan + " нужно указать количество дней");
            }
            LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
            LocalDateTime current = target.getSubscriptionEndsAt();
            // Продлеваем «от остатка»: если подписка ещё активна, дни не сгорают.
            LocalDateTime base = request.shouldExtend() && current != null && current.isAfter(now) ? current : now;
            target.setPlan(plan);
            target.setSubscriptionEndsAt(base.plusDays(request.days()));
        }
        userRepository.save(target);
        log.info("Администратор id={} меняет тариф пользователю id={} на {} (до {})",
                actorId, userId, target.getPlan(), target.getSubscriptionEndsAt());
        return toDto(target);
    }

    /** Блокировка/разблокировка: заблокированный пользователь не может войти и обновить токен. */
    @Transactional
    public AdminUserDto setBlocked(Long actorId, Long userId, BlockRequest request) {
        // Проверку «не блокируй себя» делаем до обращения к админ-запрету: сообщение
        // должно быть про конкретную кнопку, а не про абстрактного администратора.
        if (Boolean.TRUE.equals(request.blocked()) && userId.equals(actorId)) {
            throw new BusinessRuleException(
                    "Нельзя заблокировать собственный аккаунт: вы потеряете доступ к админ-панели");
        }
        User target = requireModifiableUser(actorId, userId);
        target.setBlocked(Boolean.TRUE.equals(request.blocked()));
        userRepository.save(target);
        log.info("Администратор id={} {} пользователю id={}", actorId,
                target.isBlocked() ? "блокирует доступ" : "снимает блокировку", userId);
        return toDto(target);
    }

    /**
     * Администраторов не трогаем: их тариф бессрочный, а доступ к админке
     * определяется ролью, а не кнопками в таблице.
     */
    private User requireModifiableUser(Long actorId, Long userId) {
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден: " + userId));
        if (target.isAdmin()) {
            throw new BusinessRuleException(
                    "Тариф и блокировка администратора менять нельзя: ADMIN выдаётся только совпадением email со свойством app.admin.email");
        }
        return target;
    }

    private AdminUserDto toDto(User user) {
        return new AdminUserDto(UserDto.from(user), purchaseBatchRepository.countByUserId(user.getId()));
    }
}
