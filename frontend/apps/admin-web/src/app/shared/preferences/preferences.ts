import { Component, effect, inject, Injectable } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatSelectModule } from '@angular/material/select';
import { MatTooltipModule } from '@angular/material/tooltip';

import { injectTranslations } from '@davidia/plugin-api';

import { LanguagePreference } from '@core/i18n/language-preference';
import { shellTranslations } from '@core/i18n/shell-translations';
import { preference } from '@core/preferences/preference';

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
  imports: [MatFormFieldModule, MatSelectModule],
  templateUrl: './preferences.html',
  styleUrl: './preferences.scss',
})
export class Preferences {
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
  readonly icons = {
    system: 'brightness_auto',
    light: 'light_mode',
    dark: 'dark_mode',
  };
  readonly modes = ['system', 'light', 'dark'] as const;
  readonly languages = ['system', 'zh-CN', 'en'] as const;
}
