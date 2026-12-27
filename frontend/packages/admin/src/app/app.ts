import { BreakpointObserver } from '@angular/cdk/layout';
import { Component, effect, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDividerModule } from '@angular/material/divider';
import { MatIconModule } from '@angular/material/icon';
import { MatListModule } from '@angular/material/list';
import { MatMenuModule } from '@angular/material/menu';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { activeLanguage, injectTranslations } from '@davidia/plugin-api';

import { accountTranslations } from '#core/auth/account-translations';
import { AuthService } from '#core/auth/auth.service';
import { shellTranslations } from '#core/i18n/shell-translations';
import { Navigation } from '#core/navigation/navigation';
import { Appearance } from '#core/preferences/appearance';
import { AccountPanel } from '#features/auth/account-panel';
import { tenantTranslations } from '#features/tenants/translations';
import { PreferenceActions } from '#shared/preferences/preference-actions';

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
  readonly tenantText = injectTranslations(tenantTranslations);
  private readonly notices = inject(MatSnackBar);
  readonly navigation = inject(Navigation);

  constructor() {
    inject(Appearance);
    const title = document.title;
    const language = inject(activeLanguage);

    effect(() => {
      document.documentElement.lang = language();
      const user = this.auth.user();
      document.title =
        (user?.entryName || title) +
        ' · ' +
        (user
          ? this.text()['shell.header.productName']
          : this.account()['auth.login.actions.submit']);
    });
  }

  async switchWorkspace(id: number, action: 'enter' | 'exit' = 'enter') {
    try {
      await this.auth.changeWorkspace(id, action);
    } catch {
      this.notices.open(this.tenantText().failed, undefined, { duration: 3000 });
    }
  }
}
