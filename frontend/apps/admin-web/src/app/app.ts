import { BreakpointObserver } from '@angular/cdk/layout';
import { Component, effect, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDividerModule } from '@angular/material/divider';
import { MatIconModule } from '@angular/material/icon';
import { MatListModule } from '@angular/material/list';
import { MatMenuModule } from '@angular/material/menu';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { activeLanguage, injectTranslations } from '@davidia/plugin-api';

import { accountTranslations } from '@core/auth/account-translations';
import { AuthService } from '@core/auth/auth.service';
import { shellTranslations } from '@core/i18n/shell-translations';
import { Navigation } from '@core/navigation/navigation';
import { TenantWorkspace } from '@core/navigation/tenant-workspace';
import { AccountPanel } from '@features/auth/account-panel/account-panel';
import { Appearance, PreferenceActions } from '@shared/preferences/preferences';

@Component({
  selector: 'app-root',
  imports: [
    PreferenceActions,
    AccountPanel,
    RouterLinkActive,
    RouterOutlet,
    RouterLink,
    MatButtonModule,
    MatDividerModule,
    MatIconModule,
    MatListModule,
    MatMenuModule,
    MatSidenavModule,
    MatToolbarModule,
    MatTooltipModule,
  ],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class AdminApp {
  readonly mobile = toSignal(inject(BreakpointObserver).observe('(max-width: 959px)'));
  readonly showArt = signal(true);
  readonly auth = inject(AuthService);
  readonly text = injectTranslations(shellTranslations);
  readonly account = injectTranslations(accountTranslations);
  readonly workspace = inject(TenantWorkspace);
  readonly router = inject(Router);
  readonly navigation = inject(Navigation);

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
