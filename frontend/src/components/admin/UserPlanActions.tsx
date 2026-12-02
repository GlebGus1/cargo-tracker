import { useState } from 'react';
import { App, Button, Popconfirm, Space, Tooltip } from 'antd';
import { useTranslation } from 'react-i18next';
import { adminApi } from '../../api/admin.api';
import { errorMessage } from '../../api/client';
import type { AdminUserDto, UserPlan } from '../../api/types';

interface UserPlanActionsProps {
  row: AdminUserDto;
  /** Обновлённая строка приходит с бэкенда — локально ничего не «додумываем». */
  onUpdated(row: AdminUserDto): void;
}

/**
 * Кнопки доступа в таблице админ-панели.
 *
 * Правила те же, что на бэкенде (`AdminUserService`):
 *  «+30/+90 дней» — продлевают подписку ОТ ОСТАТКА (оплаченные дни не сгорают),
 *  «7 дней (Тест)» — отсчитывает срок от сегодняшнего дня (plan PRO_TRIAL),
 *  «Сбросить на FREE» — снимает план и срок,
 *  «Блок / Разблок» — закрывает или открывает вход и refresh.
 *
 * Строку администратора блокируем: его тариф и доступ защищает бэкенд
 * (роль ADMIN даёт только совпадение email с app.admin.email), кнопками его
 * менять нельзя.
 */
export function UserPlanActions({ row, onUpdated }: UserPlanActionsProps) {
  const { message } = App.useApp();
  const { t } = useTranslation();
  const [busyKey, setBusyKey] = useState<string | null>(null);
  const protectedRow = row.user.role === 'ADMIN';

  const run = async (key: string, action: () => Promise<AdminUserDto>, okText: string) => {
    setBusyKey(key);
    try {
      onUpdated(await action());
      message.success(okText);
    } catch (error) {
      message.error(errorMessage(error, t('admin.messages.error')));
    } finally {
      setBusyKey(null);
    }
  };

  const grant = (key: string, plan: UserPlan, days?: number, extend?: boolean, okText?: string) =>
    run(key, () => adminApi.changePlan(row.user.id, { plan, days, extend }), okText ?? t('admin.messages.planUpdated'));

  const buttons = (
    <Space size={4} wrap>
      <Button
        size="small"
        type="primary"
        ghost
        disabled={protectedRow}
        loading={busyKey === 'pro30'}
        onClick={() => grant('pro30', 'PRO', 30, true)}
      >
        {t('admin.actions.plusDays', { days: 30 })}
      </Button>
      <Button
        size="small"
        type="primary"
        ghost
        disabled={protectedRow}
        loading={busyKey === 'pro90'}
        onClick={() => grant('pro90', 'PRO', 90, true)}
      >
        {t('admin.actions.plusDays', { days: 90 })}
      </Button>
      <Button
        size="small"
        disabled={protectedRow}
        loading={busyKey === 'test7'}
        onClick={() => grant('test7', 'PRO_TRIAL', 7, false, t('admin.messages.trialGranted'))}
      >
        {t('admin.actions.testDays', { days: 7 })}
      </Button>
      <Popconfirm
        title={t('admin.confirm.resetFree', { name: row.user.username })}
        okText={t('common.confirm')}
        cancelText={t('common.cancel')}
        onConfirm={() => grant('free', 'FREE', undefined, undefined, t('admin.messages.planReset'))}
      >
        <Button size="small" danger disabled={protectedRow} loading={busyKey === 'free'}>
          {t('admin.actions.resetFree')}
        </Button>
      </Popconfirm>
      <Button
        size="small"
        danger={!row.user.blocked}
        disabled={protectedRow}
        loading={busyKey === 'block'}
        onClick={() =>
          run(
            'block',
            () => adminApi.setBlocked(row.user.id, !row.user.blocked),
            row.user.blocked ? t('admin.messages.unblocked') : t('admin.messages.blocked'),
          )
        }
      >
        {row.user.blocked ? t('admin.actions.unblock') : t('admin.actions.block')}
      </Button>
    </Space>
  );

  if (!protectedRow) {
    return buttons;
  }

  return (
    <Tooltip title={t('admin.actions.adminProtected')}>
      <span>{buttons}</span>
    </Tooltip>
  );
}
