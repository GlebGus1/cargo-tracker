import { Tag, Tooltip } from 'antd';
import { useTranslation } from 'react-i18next';

interface PackagesCellProps {
  received: number;
  expected: number;
}

/**
 * Учёт мест по накладной («2/5»): сколько коробов приняли и сколько ждали.
 *
 * Правила подсветки простые:
 * - принято меньше, чем ожидалось — груз не досчитались (warning);
 * - принято больше — пересортица/лишние места (error);
 * - равные — всё на месте (success).
 */
export function PackagesCell({ received, expected }: PackagesCellProps) {
  const { t } = useTranslation();

  if (expected <= 0 && received <= 0) {
    return <span className="muted">{t('common.dash')}</span>;
  }

  const missing = expected - received;
  const color = missing > 0 ? 'warning' : missing < 0 ? 'error' : 'success';

  return (
    <Tooltip
      title={
        missing > 0
          ? t('items.packages.missing', { count: missing })
          : missing < 0
            ? t('items.packages.extra', { count: -missing })
            : t('items.packages.complete')
      }
    >
      <span className="packages-cell">
        <Tag color={color} className="nowrap">
          {received}/{expected}
        </Tag>
      </span>
    </Tooltip>
  );
}
