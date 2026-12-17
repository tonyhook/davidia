import { Component, effect, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatDividerModule } from '@angular/material/divider';
import { MatIconModule } from '@angular/material/icon';
import { MatMenuModule } from '@angular/material/menu';
import { MatToolbarModule } from '@angular/material/toolbar';
import { RouterLink, RouterOutlet } from '@angular/router';

import { activeLanguage, injectTranslations } from '@davidia/plugin-api';

import { accountTranslations } from '@core/auth/account-translations';
import { AuthService } from '@core/auth/auth.service';
import { shellTranslations } from '@core/i18n/shell-translations';
import { AccountPanel } from '@features/auth/account-panel/account-panel';
import { Appearance, PreferenceActions } from '@shared/preferences/preferences';

@Component({
  selector: 'app-root',
  imports: [
    PreferenceActions,
    AccountPanel,
    RouterOutlet,
    RouterLink,
    MatButtonModule,
    MatDividerModule,
    MatIconModule,
    MatMenuModule,
    MatToolbarModule,
  ],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class AdminApp {
  readonly showArt = signal(true);
  readonly auth = inject(AuthService);
  readonly text = injectTranslations(shellTranslations);
  readonly account = injectTranslations(accountTranslations);

  constructor() {
    inject(Appearance);
    const language = inject(activeLanguage);
    effect(() => {
      document.documentElement.lang = language();
      document.title = this.auth.user()
        ? this.text()['shell.header.productName']
        : this.account()['auth.login.actions.submit'];
    });
  }
}
