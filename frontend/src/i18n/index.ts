import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';

import en from './locales/en.json';
import ru from './locales/ru.json';
import zh from './locales/zh.json';

/**
 * Локализация интерфейса.
 *
 * Язык хранится в localStorage, поэтому после перезагрузки страницы
 * (и после выхода/входа) интерфейс остаётся на выбранном языке.
 * Тот же код языка уходит на backend в `?lang=` для выгрузки Excel.
 */

export const LANG_STORAGE_KEY = 'cargo_ui_lang';
export type UiLang = 'zh' | 'ru' | 'en';

export const UI_LANGS: UiLang[] = ['zh', 'ru', 'en'];
export const FALLBACK_LANG: UiLang = 'ru';

function fromStorage(): UiLang | null {
  try {
    const stored = localStorage.getItem(LANG_STORAGE_KEY);
    return UI_LANGS.includes(stored as UiLang) ? (stored as UiLang) : null;
  } catch {
    return null;
  }
}

function fromBrowser(): UiLang {
  const nav = (navigator.language ?? '').toLowerCase();
  if (nav.startsWith('zh')) return 'zh';
  if (nav.startsWith('en')) return 'en';
  return FALLBACK_LANG;
}

export function detectLanguage(): UiLang {
  return fromStorage() ?? fromBrowser();
}

/** Код языка для Intl: влияет на разделители разрядов и даты. */
export function intlLocale(lang: string = i18n.language): string {
  if (lang.startsWith('zh')) return 'zh-CN';
  if (lang.startsWith('en')) return 'en-US';
  return 'ru-RU';
}

export function isUiLang(value: string): value is UiLang {
  return (UI_LANGS as string[]).includes(value);
}

export function setUiLanguage(lang: UiLang) {
  try {
    localStorage.setItem(LANG_STORAGE_KEY, lang);
  } catch {
    /* localStorage может быть недоступен (инкогнит-режим) — не критично */
  }
  document.documentElement.lang = lang;
  void i18n.changeLanguage(lang);
}

void i18n.use(initReactI18next).init({
  resources: {
    ru: { translation: ru },
    en: { translation: en },
    zh: { translation: zh },
  },
  lng: detectLanguage(),
  fallbackLng: FALLBACK_LANG,
  interpolation: { escapeValue: false },
});

document.documentElement.lang = i18n.language;

export default i18n;
