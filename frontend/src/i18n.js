import i18n from 'i18next';
import { initReactI18next } from 'react-i18next';
import en from './locales/en.json';
import zh from './locales/zh.json';
import zhTW from './locales/zh-TW.json';
import es from './locales/es.json';
import ja from './locales/ja.json';
import pt from './locales/pt.json';
import fr from './locales/fr.json';
import de from './locales/de.json';
import ko from './locales/ko.json';

const detectDefaultLanguage = () => {
  const saved = localStorage.getItem('language');
  if (saved) return saved;
  const nav = (typeof navigator !== 'undefined' ? navigator.language || '' : '').toLowerCase();
  if (nav.startsWith('zh-tw') || nav.startsWith('zh-hk') || nav.startsWith('zh-mo') || nav.includes('hant')) {
    return 'zh-TW';
  }
  if (nav.startsWith('zh')) {
    return 'zh';
  }
  return 'en';
};

i18n
  .use(initReactI18next)
  .init({
    resources: {
      en: { translation: en },
      zh: { translation: zh },
      'zh-TW': { translation: zhTW },
      'zh-Hant': { translation: zhTW },
      es: { translation: es },
      ja: { translation: ja },
      pt: { translation: pt },
      fr: { translation: fr },
      de: { translation: de },
      ko: { translation: ko },
    },
    lng: detectDefaultLanguage(),
    fallbackLng: 'en',
    interpolation: { escapeValue: false },
  })
  .then();

export default i18n;
