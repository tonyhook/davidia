import { inject } from '@angular/core';

import { injectTranslations } from '@davidia/plugin-api';

import { LanguageService } from '#core/i18n/language.service';
import { shellTranslations } from '#core/i18n/shell-translations';
import { Appearance } from '#core/preferences/appearance';

const languages = [
  { value: 'system' },
  {
    value: 'zh-CN',
    name: '简体中文',
  },
  {
    value: 'en',
    name: 'English',
  },
] as const;

const appearanceOptions = {
  system: {
    icon: 'brightness_auto',
    label: 'shell.header.systemDefault',
  },
  light: {
    icon: 'light_mode',
    label: 'shell.header.light',
  },
  dark: {
    icon: 'dark_mode',
    label: 'shell.header.dark',
  },
} as const;
const modes = ['system', 'light', 'dark'] as const;

export function injectPreferenceControls() {
  return {
    language: inject(LanguageService).preference,
    appearance: inject(Appearance).preference,
    text: injectTranslations(shellTranslations),
    languages,
    modes,
    options: appearanceOptions,
  };
}
