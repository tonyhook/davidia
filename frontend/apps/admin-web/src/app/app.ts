import { Component, effect, inject, signal } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { activeLanguage, injectTranslations } from '@davidia/plugin-api';

import { accountTranslations } from '@core/auth/account-translations';
import { AuthService } from '@core/auth/auth.service';
import { shellTranslations } from '@core/i18n/shell-translations';
import { AccountPanel } from '@features/auth/account-panel/account-panel';
import { Preferences } from '@shared/preferences/preferences';

@Component({
  selector: 'app-root',
  imports: [Preferences, AccountPanel, RouterOutlet],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class AdminApp {
  readonly showArt = signal(true);
  readonly auth = inject(AuthService);

  constructor() {
    const language = inject(activeLanguage);
    const text = injectTranslations(shellTranslations);
    const account = injectTranslations(accountTranslations);
    effect(() => {
      document.documentElement.lang = language();
      document.title = this.auth.user()
        ? text()['shell.header.productName']
        : account()['auth.login.actions.submit'];
    });
  }
}
