import { Component, effect, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { activeLanguage, injectTranslations } from '@davidia/plugin-api';

import { shellTranslations } from '@core/i18n/shell-translations';
import { Preferences } from '@shared/preferences/preferences';

@Component({
  selector: 'app-root',
  imports: [Preferences, RouterOutlet],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class AdminApp {
  constructor() {
    const language = inject(activeLanguage);
    const text = injectTranslations(shellTranslations);
    effect(() => {
      document.documentElement.lang = language();
      document.title = 'Davidia · ' + text()['shell.header.productName'];
    });
  }
}
