import { Component, effect, inject } from '@angular/core';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatSelectModule } from '@angular/material/select';

import { injectTranslations } from '@davidia/plugin-api';

import { LanguagePreference } from '@core/i18n/language-preference';
import { shellTranslations } from '@core/i18n/shell-translations';
import { preference } from '@core/preferences/preference';

@Component({
  selector: 'app-preferences',
  imports: [MatFormFieldModule, MatSelectModule],
  templateUrl: './preferences.html',
  styleUrl: './preferences.scss',
})
export class Preferences {
  readonly language = inject(LanguagePreference).preference;
  readonly text = injectTranslations(shellTranslations);
  readonly appearance = preference('davidia.appearance', ['light', 'dark'] as const);

  constructor() {
    effect(() => {
      const mode = this.appearance.value();
      document.documentElement.style.colorScheme = mode === 'system' ? '' : mode;
    });
  }
}
