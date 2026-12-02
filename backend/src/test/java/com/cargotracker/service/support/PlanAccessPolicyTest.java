package com.cargotracker.service.support;

import com.cargotracker.entity.Role;
import com.cargotracker.entity.User;
import com.cargotracker.entity.UserPlan;
import com.cargotracker.exception.PlanRestrictionException;
import com.cargotracker.repository.PurchaseBatchRepository;
import com.cargotracker.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Тарифные правила — самое хрупкое место новой модели: их легко «случайно»
 * открыть для FREE. Поэтому проверяем напрямую: кому разрешено создавать партии
 * сверх лимита и кому доступен экспорт в Excel.
 *
 * Репозитории — моки, лимит подставля через ReflectionTestUtils (в боевом коде
 * его заполняет Spring из app.plan.free-batch-limit).
 */
@ExtendWith(MockitoExtension.class)
class PlanAccessPolicyTest {

    private static final long USER_ID = 7L;

    @Mock
    private UserRepository userRepository;
    @Mock
    private PurchaseBatchRepository purchaseBatchRepository;

    private PlanAccessPolicy policy;

    @BeforeEach
    void setUp() {
        policy = new PlanAccessPolicy(userRepository, purchaseBatchRepository);
        ReflectionTestUtils.setField(policy, "freeBatchLimit", 2);
    }

    @Test
    @DisplayName("FREE: третья партия запрещена (PRO_REQUIRED), лимит берётся из конфига")
    void freeUserIsStoppedOnThirdBatch() {
        givenUser(user(USER_ID, Role.USER, UserPlan.FREE, null));
        when(purchaseBatchRepository.countByUserId(USER_ID)).thenReturn(2L);

        assertThatThrownBy(() -> policy.assertBatchCreationAllowed(USER_ID))
                .isInstanceOf(PlanRestrictionException.class)
                .hasMessageContaining("не более 2 партий");
    }

    @Test
    @DisplayName("FREE: пока партий меньше лимита — создание разрешено и запрос к тарифу есть")
    void freeUserWithinLimitIsAllowed() {
        givenUser(user(USER_ID, Role.USER, UserPlan.FREE, null));
        when(purchaseBatchRepository.countByUserId(USER_ID)).thenReturn(1L);

        assertThatCode(() -> policy.assertBatchCreationAllowed(USER_ID)).doesNotThrowAnyException();
        verify(purchaseBatchRepository).countByUserId(USER_ID);
    }

    @Test
    @DisplayName("ADMIN создаёт партии сколько угодно: счётчик партий даже не запрашивается")
    void adminIgnoresBatchLimit() {
        givenUser(user(USER_ID, Role.ADMIN, UserPlan.PRO, null));

        assertThatCode(() -> policy.assertBatchCreationAllowed(USER_ID)).doesNotThrowAnyException();
        verify(purchaseBatchRepository, never()).countByUserId(anyLong());
    }

    @Test
    @DisplayName("PRO с активной датой: лимита нет; PRO с истёкшей датой снова считается FREE")
    void expiredProIsTreatedAsFree() {
        LocalDateTime now = LocalDateTime.now(java.time.ZoneOffset.UTC);

        givenUser(user(USER_ID, Role.USER, UserPlan.PRO, now.plusDays(5)));
        assertThatCode(() -> policy.assertBatchCreationAllowed(USER_ID)).doesNotThrowAnyException();

        // Дата в прошлом -> подписка не активна, включается лимит FREE.
        givenUser(user(USER_ID, Role.USER, UserPlan.PRO, now.minusDays(1)));
        when(purchaseBatchRepository.countByUserId(USER_ID)).thenReturn(2L);
        assertThatThrownBy(() -> policy.assertBatchCreationAllowed(USER_ID))
                .isInstanceOf(PlanRestrictionException.class);
    }

    @Test
    @DisplayName("PRO_TRIAL без даты окончания считается истёкшим (его выдают только со сроком)")
    void proTrialWithoutEndDateIsNotActive() {
        User user = user(USER_ID, Role.USER, UserPlan.PRO_TRIAL, null);

        assertThat(policy.hasActivePro(user)).isFalse();
    }

    @Test
    @DisplayName("FREE: экспорт Excel закрыт; PRO и ADMIN — открыт")
    void exportIsProOnly() {
        givenUser(user(USER_ID, Role.USER, UserPlan.FREE, null));
        assertThatThrownBy(() -> policy.assertExportAllowed(USER_ID))
                .isInstanceOf(PlanRestrictionException.class)
                .hasMessageContaining("только на тарифе PRO");

        givenUser(user(USER_ID, Role.USER, UserPlan.PRO,
                LocalDateTime.now(java.time.ZoneOffset.UTC).plusDays(1)));
        assertThatCode(() -> policy.assertExportAllowed(USER_ID)).doesNotThrowAnyException();

        givenUser(user(USER_ID, Role.ADMIN, UserPlan.PRO, null));
        assertThatCode(() -> policy.assertExportAllowed(USER_ID)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Ответ содержит машинный код PRO_REQUIRED — фронт по нему показывает модалку")
    void restrictionCarriesMachineCode() {
        assertThat(new PlanRestrictionException("текст").code()).isEqualTo("PRO_REQUIRED");
    }

    // ------------------------------------------------------------------ helpers

    private void givenUser(User user) {
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
    }

    private static User user(Long id, Role role, UserPlan plan, LocalDateTime subscriptionEndsAt) {
        return User.builder()
                .id(id)
                .username("user-" + id)
                .email("user" + id + "@cargotracker.local")
                .password("unused")
                .role(role)
                .plan(plan)
                .subscriptionEndsAt(subscriptionEndsAt)
                .blocked(false)
                .build();
    }
}
