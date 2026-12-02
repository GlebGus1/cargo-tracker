package com.cargotracker.service.support;

import com.cargotracker.entity.User;
import com.cargotracker.exception.NotFoundException;
import com.cargotracker.exception.PlanRestrictionException;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

/**
 * Единая точка ответа на вопрос «разрешено ли это действие текущему тарифу?».
 *
 * Правила (сформулированы один раз здесь, а не размазаны по сервисам):
 * <ul>
 *   <li>ADMIN всегда как на PRO: роль ADMIN означает бессрочный PRO (см. {@link AdminAccountPolicy});</li>
 *   <li>USER на FREE может создать не более {@code app.plan.free-batch-limit} партий
 *       (по умолчанию 2) и не может выгружать Excel — так у пользователя есть
 *       мотивация попросить PRO у администратора;</li>
 *   <li>USER с PRO или PRO_TRIAL действует, пока не истёк {@code subscriptionEndsAt}:
 *       лимитов и блокировок для него нет.</li>
 * </ul>
 *
 * Про срочность: сравнение ведём по UTC — та же зона, в которой Hibernate хранит даты
 * (hibernate.jdbc.time_zone=UTC), поэтому «истекло/не истекло» не зависит от часового пояса ОС.
 */
@Component
@RequiredArgsConstructor
public class PlanAccessPolicy {

    private static final String BATCH_LIMIT_MESSAGE =
            "Тариф FREE позволяет создать не более %d партий. "
                    + "Чтобы вести больше заказов, попросите администратора выдать вам PRO.";

    private static final String EXPORT_MESSAGE =
            "Экспорт партии в Excel (и выгрузка с фотографиями) доступен только на тарифе PRO. "
                    + "Просьба обратиться к администратору.";

    private final UserRepository userRepository;
    private final PurchaseBatchRepository purchaseBatchRepository;

    /** Сколько партий разрешено пользователю на FREE. Меняется конфигом без пересборки. */
    @Value("${app.plan.free-batch-limit:2}")
    private int freeBatchLimit;

    /** Активен ли платный тариф (PRO / PRO_TRIAL) у пользователя прямо сейчас. */
    public boolean hasActivePro(User user) {
        return user.isAdmin() || user.isSubscriptionActive(LocalDateTime.now(ZoneOffset.UTC));
    }

    /**
     * Проверка перед POST /api/batches: на FREE после двух партий — PRO_REQUIRED.
     * ADMIN и владельцы активной подписки проходят дальше без ограничений.
     */
    public void assertBatchCreationAllowed(Long userId) {
        User user = requireUser(userId);
        if (hasActivePro(user)) {
            return;
        }
        long created = purchaseBatchRepository.countByUserId(userId);
        if (created >= freeBatchLimit) {
            throw new PlanRestrictionException(String.format(BATCH_LIMIT_MESSAGE, freeBatchLimit));
        }
    }

    /** Проверка перед выгрузкой .xlsx: FREE-пользователю экспорт закрыт. */
    public void assertExportAllowed(Long userId) {
        if (!hasActivePro(requireUser(userId))) {
            throw new PlanRestrictionException(EXPORT_MESSAGE);
        }
    }

    /** Лимит партий на FREE — отдаём фронтенду, чтобы подсказка была без «магической двойки». */
    public int freeBatchLimit() {
        return freeBatchLimit;
    }

    public User requireUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Пользователь не найден"));
    }
}
