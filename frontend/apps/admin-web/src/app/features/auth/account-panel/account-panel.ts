import { NgTemplateOutlet } from '@angular/common';
import { HttpErrorResponse, HttpStatusCode } from '@angular/common/http';
import { Component, computed, inject, linkedSignal, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';

import { injectTranslations, requestErrors } from '@davidia/plugin-api';

import { accountTranslations } from '@core/auth/account-translations';
import { AuthService } from '@core/auth/auth.service';
import { shellTranslations } from '@core/i18n/shell-translations';
import { TenantWorkspace } from '@core/navigation/tenant-workspace';
import { Preferences } from '@shared/preferences/preferences';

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
  private readonly workspace = inject(TenantWorkspace);
  private readonly router = inject(Router);
  readonly shellText = injectTranslations(shellTranslations);
  readonly reveal = signal(false);
  readonly auth = inject(AuthService);
  readonly switching = linkedSignal({
    source: this.auth.user,
    computation: () => false,
  });
  private readonly accountText = injectTranslations(accountTranslations);
  private readonly requestText = inject(requestErrors).text;
  readonly text = computed(() => ({
    ...this.accountText(),
    ...this.requestText(),
  }));

  readonly roles = computed(() => {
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

  readonly changing = linkedSignal({
    source: this.auth.user,
    computation: () => false,
  });
  readonly saving = signal(false);
  readonly changeError = signal<string | null>(null);

  async change(event: SubmitEvent, current: string, next: string, confirm: string) {
    event.preventDefault();
    if (this.saving()) {
      return;
    }
    if (next !== confirm) {
      this.changeError.set(this.text()['account.profile.mismatch']);
      return;
    }
    this.saving.set(true);
    this.changeError.set(null);
    try {
      await this.auth.changePassword(current, next);
    } catch (error) {
      this.changeError.set(
        error instanceof HttpErrorResponse && error.status === HttpStatusCode.BadRequest
          ? this.text()['account.profile.invalid']
          : this.text()['account.profile.failed'],
      );
    } finally {
      this.saving.set(false);
    }
  }

  async login(event: SubmitEvent, username: string, password: string) {
    event.preventDefault();
    const switching = this.switching();
    await this.auth.login(username, password);
    if (!switching && this.auth.user()) {
      await this.workspace.open();
      if (!this.router.url.startsWith('/join#')) {
        await this.router.navigateByUrl('/', { replaceUrl: true });
      }
    }
  }

  cancel() {
    this.auth.cancelLogin();
    this.switching.set(false);
    this.reveal.set(false);
  }
}
