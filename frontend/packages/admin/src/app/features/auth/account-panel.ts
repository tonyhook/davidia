import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';

import { injectTranslations, requestErrors } from '@davidia/plugin-api';

import { accountTranslations } from '#core/auth/account-translations';
import { AuthService } from '#core/auth/auth.service';
import { shellTranslations } from '#core/i18n/shell-translations';
import { tenantTranslations } from '#features/tenants/translations';
import { Preferences } from '#shared/preferences/preferences';

@Component({
  selector: 'app-account-panel',
  imports: [
    NgTemplateOutlet,
    Preferences,
    MatButtonModule,
    MatCardModule,
    MatIconModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  templateUrl: './account-panel.html',
  styleUrl: './account-panel.scss',
})
export class AccountPanel {
  private readonly router = inject(Router);
  readonly auth = inject(AuthService);
  private readonly accountText = injectTranslations(accountTranslations);
  private readonly requestText = inject(requestErrors).text;
  private readonly tenantText = injectTranslations(tenantTranslations);
  readonly shellText = injectTranslations(shellTranslations);

  readonly reveal = signal(false);
  readonly switching = linkedSignal({
    source: this.auth.user,
    computation: () => false,
  });
  readonly text = computed(() => ({
    ...this.accountText(),
    ...this.requestText(),
  }));

  readonly roles = computed(() => {
    const tenant = this.auth.workspace();
    if (tenant) {
      return tenant.administrator ? this.tenantText().tenantAdmin : this.tenantText().ordinary;
    }

    const text = this.accountText();
    const names = {
      GLOBAL_ADMIN: text['account.roles.globalAdmin'],
      BIZ_ADMIN: text['account.roles.bizAdmin'],
    };
    return (
      this.auth
        .user()
        ?.platformRoles.map((role) => names[role])
        .join(' · ') || text['account.roles.user']
    );
  });

  async login(event: SubmitEvent, username: string, password: string) {
    event.preventDefault();
    const switching = this.switching();

    await this.auth.login(username, password);
    if (!switching && this.auth.user() && !this.router.url.startsWith('/join#')) {
      await this.router.navigateByUrl('/', { replaceUrl: true });
    }
  }

  cancel() {
    this.auth.cancelLogin();
    this.switching.set(false);
    this.reveal.set(false);
  }
}
