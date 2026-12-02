import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import { App as AntApp, ConfigProvider } from 'antd';
import enUS from 'antd/locale/en_US';
import ruRU from 'antd/locale/ru_RU';
import zhCN from 'antd/locale/zh_CN';
import { useTranslation } from 'react-i18next';
import './i18n';
import { AppRoutes } from './App';
import { AuthProvider } from './auth/AuthContext';
import { PlanGateProvider } from './components/plan/PlanGateProvider';
import type { UiLang } from './i18n';
import './styles.css';

/** Локали Ant Design: подписи пагинации, сортировки, пустых таблиц и т.д. */
const ANT_LOCALES = { ru: ruRU, en: enUS, zh: zhCN } as const;

function antLocale(language: string) {
  const code = (language ?? 'ru').slice(0, 2) as UiLang;
  return ANT_LOCALES[code] ?? ruRU;
}

/**
 * Локаль Ant Design подбирается по текущему языку интерфейса:
 * useTranslation перерисовывает дерево при смене языка.
 */
function Root() {
  const { i18n } = useTranslation();

  return (
    <ConfigProvider
      locale={antLocale(i18n.language)}
      theme={{ token: { colorPrimary: '#1677ff', borderRadius: 8 } }}
    >
      <AntApp>
        <BrowserRouter>
          <AuthProvider>
            {/* Один общий экземпляр модалки «что даёт PRO»: её вызывают и бейдж тарифа,
                и отказ бэкенда 403 PRO_REQUIRED при создании партии или выгрузке. */}
            <PlanGateProvider>
              <AppRoutes />
            </PlanGateProvider>
          </AuthProvider>
        </BrowserRouter>
      </AntApp>
    </ConfigProvider>
  );
}

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <Root />
  </StrictMode>,
);
