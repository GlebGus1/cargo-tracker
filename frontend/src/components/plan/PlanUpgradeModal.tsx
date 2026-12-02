import { Alert, Modal, Typography } from 'antd';
import { useTranslation } from 'react-i18next';
import { usePlanInfo } from './usePlanInfo';

interface PlanUpgradeModalProps {
  open: boolean;
  onClose(): void;
}

/**
 * Модалка «что даёт тариф PRO»: открывается кликом по бейджу FREE, кнопкой
 * «Новая партия» при упоре в лимит и при отказе выгрузки Excel (403 PRO_REQUIRED).
 *
 * Числа (лимит партий) и контакт администратора берутся с бэкенда — если запрос
 * не удался, показываем общие формулировки без цифр, чтобы не врать пользователю.
 */
export function PlanUpgradeModal({ open, onClose }: PlanUpgradeModalProps) {
  const { t } = useTranslation();
  const { info } = usePlanInfo(open);
  const limit = info?.freeBatchLimit;

  return (
    <Modal
      open={open}
      onCancel={onClose}
      footer={null}
      title={t('plan.modal.title')}
      width={520}
    >
      <Typography.Paragraph>{t('plan.modal.lead')}</Typography.Paragraph>

      <Typography.Title level={5}>{t('plan.modal.freeTitle')}</Typography.Title>
      <ul className="plan-list">
        <li>{limit ? t('plan.modal.freeLimit', { limit }) : t('plan.modal.freeLimitGeneric')}</li>
        <li>{t('plan.modal.freeNoExport')}</li>
      </ul>

      <Typography.Title level={5}>{t('plan.modal.proTitle')}</Typography.Title>
      <ul className="plan-list">
        <li>{t('plan.modal.proUnlimited')}</li>
        <li>{t('plan.modal.proExport')}</li>
        <li>{t('plan.modal.proPhoto')}</li>
      </ul>

      <Alert
        type="info"
        showIcon
        style={{ marginTop: 12 }}
        message={t('plan.modal.grantedByAdmin')}
        description={
          info?.adminContact ? (
            <Typography.Paragraph style={{ marginBottom: 0 }} copyable={{ text: info.adminContact }}>
              {t('plan.modal.contact', { email: info.adminContact })}
            </Typography.Paragraph>
          ) : (
            t('plan.modal.contactUnknown')
          )
        }
      />
    </Modal>
  );
}
