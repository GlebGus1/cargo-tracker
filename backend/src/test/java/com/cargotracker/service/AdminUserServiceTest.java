package com.cargotracker.service;

import com.cargotracker.dto.admin.BlockRequest;
import com.cargotracker.dto.admin.GrantPlanRequest;
import com.cargotracker.entity.Role;
import com.cargotracker.entity.User;
import com.cargotracker.entity.UserPlan;
import com.cargotracker.exception.BusinessRuleException;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Логика админ-панели: выдача PRO, продление «от остатка», сброс на FREE и блокировки.
 * Здесь важны два правила, которые легко сломать:
 *  1) администратора нельзя разжаловать или заблокировать кнопками (роль даёт только
 *     совпадение email с app.admin.email);
 *  2) дни прибавляются к остатку активной подписки, а не заменяют его,
 *     иначе у пользователя «сгорают» оплаченные дни.
 */
@ExtendWith(MockitoExtension.class)
class AdminUserServiceTest {

    private static final long ADMIN_ID = 1L;
    private static final long USER_ID = 7L;

    @Mock
    private UserRepository userRepository;
    @Mock
    private PurchaseBatchRepository purchaseBatchRepository;

    private AdminUserService service;

    @BeforeEach
    void setUp() {
        // Сервис строим здесь, а не в инициализаторе поля: Mockito подставляет
        // моки в поля класса уже ПОСЛЕ создания экземпляра теста.
        service = new AdminUserService(userRepository, purchaseBatchRepository);
    }

    @Test
    @DisplayName("+30 дней пользователю без подписки: план PRO, срок ~30 дней от сегодня")
    void grantsProFromNowWhenNoActiveSubscription() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user(UserPlan.FREE, null, false)));

        service.changePlan(ADMIN_ID, USER_ID, new GrantPlanRequest(UserPlan.PRO, 30, null));

        User saved = captureSaved();
        assertThat(saved.getPlan()).isEqualTo(UserPlan.PRO);
        assertThat(saved.getSubscriptionEndsAt())
                .isAfter(LocalDateTime.now(ZoneOffset.UTC).plusDays(29))
                .isBefore(LocalDateTime.now(ZoneOffset.UTC).plusDays(31));
    }

    @Test
    @DisplayName("Повторная выдача продлевает от остатка: оплаченные дни не сгорают")
    void extendsExistingSubscriptionWithoutLosingDays() {
        LocalDateTime inTenDays = LocalDateTime.now(ZoneOffset.UTC).plusDays(10);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user(UserPlan.PRO, inTenDays, false)));

        service.changePlan(ADMIN_ID, USER_ID, new GrantPlanRequest(UserPlan.PRO, 30, true));

        User saved = captureSaved();
        assertThat(saved.getSubscriptionEndsAt())
                .isAfter(inTenDays.plusDays(29))
                .isBefore(inTenDays.plusDays(31));
    }

    @Test
    @DisplayName("Кнопка «7 дней (Тест)» (extend=false) отсчитывает срок от сегодняшнего дня")
    void testGrantStartsFromToday() {
        LocalDateTime inTenDays = LocalDateTime.now(ZoneOffset.UTC).plusDays(10);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user(UserPlan.PRO, inTenDays, false)));

        service.changePlan(ADMIN_ID, USER_ID, new GrantPlanRequest(UserPlan.PRO_TRIAL, 7, false));

        User saved = captureSaved();
        assertThat(saved.getPlan()).isEqualTo(UserPlan.PRO_TRIAL);
        assertThat(saved.getSubscriptionEndsAt())
                .isAfter(LocalDateTime.now(ZoneOffset.UTC).plusDays(6))
                .isBefore(LocalDateTime.now(ZoneOffset.UTC).plusDays(8));
    }

    @Test
    @DisplayName("Сброс на FREE снимает и план, и срок подписки")
    void resetsToFree() {
        when(userRepository.findById(USER_ID))
                .thenReturn(Optional.of(user(UserPlan.PRO, LocalDateTime.now(ZoneOffset.UTC).plusDays(20), false)));

        service.changePlan(ADMIN_ID, USER_ID, new GrantPlanRequest(UserPlan.FREE, null, null));

        User saved = captureSaved();
        assertThat(saved.getPlan()).isEqualTo(UserPlan.FREE);
        assertThat(saved.getSubscriptionEndsAt()).isNull();
    }

    @Test
    @DisplayName("Без количества дней PRO не выдаётся (иначе получился бы бессрочный доступ)")
    void requiresDaysForPaidPlan() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user(UserPlan.FREE, null, false)));

        assertThatThrownBy(() -> service.changePlan(ADMIN_ID, USER_ID, new GrantPlanRequest(UserPlan.PRO, null, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("количество дней");
    }

    @Test
    @DisplayName("Тариф администратора недоступен кнопкам: только совпадение email с app.admin.email")
    void adminPlanIsProtected() {
        when(userRepository.findById(ADMIN_ID)).thenReturn(Optional.of(admin()));

        assertThatThrownBy(() -> service.changePlan(ADMIN_ID, ADMIN_ID, new GrantPlanRequest(UserPlan.FREE, null, null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("администратор");
    }

    @Test
    @DisplayName("Блокировка обычного пользователя сохраняется; своего аккаунта — запрещена")
    void blocksUserButNotSelf() {
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user(UserPlan.PRO, null, false)));

        service.setBlocked(ADMIN_ID, USER_ID, new BlockRequest(true));

        User saved = captureSaved();
        assertThat(saved.isBlocked()).isTrue();
        // Тариф блокировка не трогает: сначала доступ, потом разбирательство.
        assertThat(saved.getPlan()).isEqualTo(UserPlan.PRO);

        // Свой аккаунт блокируется «на входе», ещё до обращения к репозиторию.
        assertThatThrownBy(() -> service.setBlocked(ADMIN_ID, ADMIN_ID, new BlockRequest(true)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("собственный аккаунт");
    }

    // ------------------------------------------------------------------ helpers

    private User captureSaved() {
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        return captor.getValue();
    }

    private static User user(UserPlan plan, LocalDateTime subscriptionEndsAt, boolean blocked) {
        return User.builder()
                .id(USER_ID)
                .username("tekega")
                .email("client@cargotracker.local")
                .password("unused")
                .role(Role.USER)
                .plan(plan)
                .subscriptionEndsAt(subscriptionEndsAt)
                .blocked(blocked)
                .build();
    }

    private static User admin() {
        return User.builder()
                .id(ADMIN_ID)
                .username("admin")
                .email("admin@cargotracker.local")
                .password("unused")
                .role(Role.ADMIN)
                .plan(UserPlan.PRO)
                .subscriptionEndsAt(null)
                .blocked(false)
                .build();
    }
}
