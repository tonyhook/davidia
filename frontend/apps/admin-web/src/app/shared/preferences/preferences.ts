import { Component, effect, inject, Injectable } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatTooltipModule } from '@angular/material/tooltip';

import { injectTranslations } from '@davidia/plugin-api';

import { LanguagePreference } from '@core/i18n/language-preference';
import { shellTranslations } from '@core/i18n/shell-translations';
import { preference } from '@core/preferences/preference';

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

@Injectable({ providedIn: 'root' })
export class Appearance {
  readonly preference = preference('davidia.appearance', ['light', 'dark'] as const);
  constructor() {
    effect(() => {
      const mode = this.preference.value();
      document.documentElement.style.colorScheme = mode === 'system' ? '' : mode;
    });
  }
}

@Component({
  selector: 'app-preferences',
  imports: [MatButtonToggleModule, MatIconModule],
  templateUrl: './preferences.html',
  styleUrl: './preferences.scss',
})
export class Preferences {
  readonly languages = languages;
  readonly modes = modes;
  readonly options = appearanceOptions;
  readonly language = inject(LanguagePreference).preference;
  readonly text = injectTranslations(shellTranslations);
  readonly appearance = inject(Appearance).preference;
}

@Component({
  selector: 'app-preference-actions',
  imports: [MatButtonModule, MatIconModule, MatMenuModule, MatTooltipModule],
  templateUrl: './preference-actions.html',
  styles: `
    :host {
      display: flex;
      gap: 4px;
    }
    .unselected {
      visibility: hidden;
    }
  `,
})
export class PreferenceActions {
  readonly language = inject(LanguagePreference).preference;
  readonly appearance = inject(Appearance).preference;
  readonly text = injectTranslations(shellTranslations);
  readonly languages = languages;
  readonly modes = modes;
  readonly options = appearanceOptions;
}
