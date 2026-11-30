import { Button, Space, Tooltip } from 'antd';
import { useTranslation } from 'react-i18next';
import { UI_LANGS, setUiLanguage, type UiLang } from '../i18n';

/** Короткие подписи переключателя: 中文 | RU | EN. */
const SHORT_LABEL: Record<UiLang, string> = {
  zh: '中文',
  ru: 'RU',
  en: 'EN',
};

interface LanguageSwitcherProps {
  size?: 'small' | 'middle' | 'large';
  /** true — тёмная шапка (белый текст неактивных кнопок), false — светлый фон. */
  onDark?: boolean;
}

/**
 * Переключатель языка в шапке. Выбор пишется в localStorage
 * (см. `setUiLanguage`), поэтому остаётся после перезагрузки и перезахода.
 */
export function LanguageSwitcher({ size = 'small', onDark = true }: LanguageSwitcherProps) {
  const { i18n, t } = useTranslation();
  const current = (UI_LANGS as string[]).includes(i18n.language) ? i18n.language : 'ru';

  return (
    <Space size={2} role="group" aria-label={t('app.language')}>
      {UI_LANGS.map((lang) => {
        const active = lang === current;
        return (
          <Tooltip key={lang} title={t(`languages.${lang}`)}>
            <Button
              size={size}
              type={active ? 'primary' : 'text'}
              style={active ? undefined : onDark ? { color: '#fff' } : undefined}
              onClick={() => setUiLanguage(lang)}
            >
              {SHORT_LABEL[lang]}
            </Button>
          </Tooltip>
        );
      })}
    </Space>
  );
}
