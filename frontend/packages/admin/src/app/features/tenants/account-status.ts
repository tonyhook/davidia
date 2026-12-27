import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';
import { managementFailure } from '#core/http/management-failure';

import { accountsPath, type BusinessAccount } from './records';
import { tenantTranslations } from './translations';

@Component({
  selector: 'app-account-status',
  imports: [MatButtonModule, MatDialogModule, MatProgressBarModule],
  templateUrl: './account-status.html',
})
export class AccountStatus implements DialogDismissal {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<AccountStatus, boolean>);
  readonly account = inject<BusinessAccount>(MAT_DIALOG_DATA);
  readonly text = injectTranslations(tenantTranslations);
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);

  canDismiss() {
    return !this.busy();
  }

  async save() {
    if (this.busy()) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);
    const { id, enabled, version } = this.account;

    try {
      await firstValueFrom(
        this.http.put(accountsPath + '/' + id + '/status', {
          enabled: !enabled,
          version,
        }),
      );
      this.ref.close(true);
    } catch (error) {
      this.error.set(managementFailure(error));
    } finally {
      this.busy.set(false);
    }
  }
}
