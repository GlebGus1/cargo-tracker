import { Tag, Tooltip } from 'antd';
import { useTranslation } from 'react-i18next';
import type { UserDto } from '../api/types';
import { formatPlainDate } from '../utils/format';

interface PlanBadgeProps {
  user: UserDto;
  /** Клик по бесплатному тарифу открывает модалку «что даёт PRO и у кого просить». */
  onUpgradeClick?(): void;
}

/**
 * Бейдж тарифа в шапке. Правила такие же, как в бэкенде (`PlanAccessPolicy`):
 *  ADMIN              -> «ADMIN · PRO»: доступ бессрочный, дней не показываем;
 *  USER с PRO/PRO_TRIAL -> «PRO (до ДД.ММ.ГГГГ)»;
 *  USER на FREE       -> «FREE», и по клику открывается модалка с условиями PRO.
 *
 * Итог «доступен ли PRO сейчас» считает бэкенд (`proActive`): у истёкшей подписки
 * он false, поэтому бейдж честно возвращается к FREE, а не рисует зелёную дату.
 */
export function PlanBadge({ user, onUpgradeClick }: PlanBadgeProps) {
  const { t } = useTranslation();

  if (user.role === 'ADMIN') {
    return (
      <Tooltip title={t('app.plan.adminHint')}>
        <Tag color="gold" className="nowrap plan-badge">
          {t('app.plan.adminBadge')}
        </Tag>
      </Tooltip>
    );
  }

  if (user.proActive) {
    const label = user.subscriptionEndsAt
      ? t('app.plan.proUntil', { date: formatPlainDate(user.subscriptionEndsAt) })
      : t('app.plan.pro');
    const tooltip =
      user.planDaysLeft === null || user.planDaysLeft === undefined
        ? t('app.plan.proPermanentHint')
        : t('app.plan.proDaysHint', { days: user.planDaysLeft });
    return (
      <Tooltip title={tooltip}>
        <Tag color="green" className="nowrap plan-badge">
          {label}
        </Tag>
      </Tooltip>
    );
  }

  // FREE (или истёкшая подписка): кликабельный бейдж — так пользователь сразу видит,
  // где взять PRO, а не натыкается на отказ 403 при создании третьей партии.
  const expired =
    user.plan !== 'FREE' && user.subscriptionEndsAt
      ? t('app.plan.expired', { date: formatPlainDate(user.subscriptionEndsAt) })
      : t('app.plan.freeHint');

  return (
    <Tooltip title={expired}>
      <Tag
        color="default"
        className="nowrap plan-badge plan-badge-clickable"
        onClick={onUpgradeClick}
        role="button"
        tabIndex={0}
        onKeyDown={(event) => {
          if (event.key === 'Enter' || event.key === ' ') {
            onUpgradeClick?.();
          }
        }}
      >
        {t('app.plan.free')}
      </Tag>
    </Tooltip>
  );
}
