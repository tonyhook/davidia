import { computed, DestroyRef, inject, Injectable, signal } from '@angular/core';

import { languages, type Language } from '@davidia/plugin-api';

import { preference } from '#core/preferences/preference';

function browserLanguage(): Language {
  const preferred = navigator.languages.find((language) => /^(zh|en)(-|$)/i.test(language));
  return preferred?.toLowerCase().startsWith('zh') ? 'zh-CN' : 'en';
}

@Injectable({ providedIn: 'root' })
export class LanguageService {
  readonly preference = preference<Language>('davidia.language', languages);
  private readonly browser = signal(browserLanguage());
  readonly activeLanguage = computed(() => {
    const selected = this.preference.value();
    return selected === 'system' ? this.browser() : selected;
  });

  constructor() {
    const updateLanguage = () => this.browser.set(browserLanguage());
    window.addEventListener('languagechange', updateLanguage);
    inject(DestroyRef).onDestroy(() =>
      window.removeEventListener('languagechange', updateLanguage),
    );
  }
}
