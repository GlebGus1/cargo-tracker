import { useCallback, useEffect, useState } from 'react';
import { ReloadOutlined, TeamOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Space, Table, Tag, Tooltip, Typography } from 'antd';
import type { ColumnsType } from 'antd/es/table';
import { useTranslation } from 'react-i18next';
import { adminApi } from '../api/admin.api';
import { errorMessage } from '../api/client';
import type { AdminUserDto } from '../api/types';
import { UserPlanActions } from '../components/admin/UserPlanActions';
import { usePlanInfo } from '../components/plan/usePlanInfo';
import { formatPlainDate, formatDate } from '../utils/format';

export default function AdminUsersPage() {
  const { t } = useTranslation();
  const [rows, setRows] = useState<AdminUserDto[]>([]);
  const [loading, setLoading] = useState(false);
  const { info } = usePlanInfo(true);

  const [loadError, setLoadError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setLoadError(null);
    try {
      setRows(await adminApi.users());
    } catch (error) {
      // Ошибку показываем прямо на странице: таблица при этом остаётся целой,
      // а пользователь видит причину (например 403, если роль ADMIN уже снята).
      setRows([]);
      setLoadError(errorMessage(error, t('admin.messages.loadError')));
    } finally {
      setLoading(false);
    }
  }, [t]);

  useEffect(() => {
    void load();
  }, [load]);

  const onUpdated = useCallback((updated: AdminUserDto) => {
    setRows((current) => current.map((row) => (row.user.id === updated.user.id ? updated : row)));
  }, []);

  const columns: ColumnsType<AdminUserDto> = [
    {
      title: t('admin.columns.user'),
      dataIndex: ['user', 'username'],
      width: 220,
      render: (_, row) => (
        <Space direction="vertical" size={0}>
          <span className="nowrap" style={{ fontWeight: 600 }}>
            {row.user.username}
          </span>
          <span className="muted nowrap">{row.user.email}</span>
          <span className="muted nowrap">{t('admin.created', { date: formatDate(row.user.createdAt) })}</span>
        </Space>
      ),
    },
    {
      title: t('admin.columns.role'),
      dataIndex: ['user', 'role'],
      width: 110,
      render: (_, row) => (
        <Tag color={row.user.role === 'ADMIN' ? 'gold' : 'blue'}>{row.user.role}</Tag>
      ),
    },
    {
      title: t('admin.columns.plan'),
      dataIndex: ['user', 'plan'],
      width: 200,
      render: (_, row) => <PlanCell row={row} />,
    },
    {
      title: t('admin.columns.batches'),
      dataIndex: 'batchesCount',
      width: 120,
      render: (count: number, row) => {
        const atLimit = row.user.role !== 'ADMIN' && !row.user.proActive && count >= (info?.freeBatchLimit ?? 0);
        return (
          <Space direction="vertical" size={0}>
            <span className="total-cell">{count}</span>
            {atLimit ? <span className="muted nowrap">{t('admin.cell.atFreeLimit')}</span> : null}
          </Space>
        );
      },
    },
    {
      title: t('admin.columns.state'),
      width: 130,
      render: (_, row) =>
        row.user.blocked ? (
          <Tag color="red">{t('admin.state.blocked')}</Tag>
        ) : (
          <Tag color="green">{t('admin.state.active')}</Tag>
        ),
    },
    {
      title: t('admin.columns.actions'),
      width: 340,
      render: (_, row) => <UserPlanActions row={row} onUpdated={onUpdated} />,
    },
  ];

  return (
    <Space direction="vertical" size="large" style={{ width: '100%' }}>
      <Space align="center">
        <TeamOutlined style={{ fontSize: 22 }} />
        <div>
          <Typography.Title level={3} className="page-title">
            {t('admin.title')}
          </Typography.Title>
          <span className="muted">{t('admin.subtitle')}</span>
        </div>
      </Space>

      <Alert
        type="info"
        showIcon
        message={t('admin.notice.title')}
        description={
          <ul className="plan-list" style={{ margin: 0, paddingLeft: 18 }}>
            <li>{t('admin.notice.adminFromEmail')}</li>
            <li>
              {info?.freeBatchLimit
                ? t('admin.notice.freeLimit', { limit: info.freeBatchLimit })
                : t('admin.notice.freeLimitGeneric')}
            </li>
            <li>{t('admin.notice.proByAdmin')}</li>
          </ul>
        }
      />

      {loadError ? (
        <Alert
          type="error"
          showIcon
          message={loadError}
          action={
            <Button size="small" onClick={() => setLoadError(null)}>
              {t('common.close')}
            </Button>
          }
        />
      ) : null}

      <Card>
        <div className="admin-toolbar">
          <Button icon={<ReloadOutlined />} onClick={() => void load()} loading={loading}>
            {t('common.refresh')}
          </Button>
          <Tooltip title={t('admin.refresh.hint')}>
            <span className="muted">{t('admin.refresh.counter', { count: rows.length })}</span>
          </Tooltip>
        </div>
        <Table<AdminUserDto>
          rowKey={(row) => row.user.id}
          columns={columns}
          dataSource={rows}
          loading={loading}
          size="small"
          pagination={{ pageSize: 10, showSizeChanger: false }}
          locale={{ emptyText: t('admin.empty') }}
        />
      </Card>
    </Space>
  );
}

/** Тариф в таблице: бессрочный PRO у ADMIN, дата окончания у подписки, иначе FREE. */
function PlanCell({ row }: { row: AdminUserDto }) {
  const { t } = useTranslation();
  const { user } = row;

  if (user.role === 'ADMIN') {
    return (
      <Space direction="vertical" size={0}>
        <Tag color="gold">{t('app.plan.adminBadge')}</Tag>
        <span className="muted nowrap">{t('admin.cell.planForever')}</span>
      </Space>
    );
  }

  if (user.proActive) {
    return (
      <Space direction="vertical" size={0}>
        <Tag color="green">{t('app.plan.pro')}</Tag>
        <span className="muted nowrap">
          {user.subscriptionEndsAt
            ? t('admin.cell.until', { date: formatPlainDate(user.subscriptionEndsAt) })
            : t('admin.cell.planForever')}
        </span>
      </Space>
    );
  }

  const expiredNote =
    user.plan !== 'FREE' && user.subscriptionEndsAt
      ? t('app.plan.expired', { date: formatPlainDate(user.subscriptionEndsAt) })
      : t('admin.cell.noSubscription');

  return (
    <Space direction="vertical" size={0}>
      <Tag color="default">{t('app.plan.free')}</Tag>
      <span className="muted nowrap">{expiredNote}</span>
    </Space>
  );
}
