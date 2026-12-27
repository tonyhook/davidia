import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';
import { managementFailure } from '#core/http/management-failure';

import { accountsPath, type TenantEntry } from './records';
import { tenantTranslations } from './translations';

export type AccountAction =
  { kind: 'business'; entries: readonly TenantEntry[] } | { kind: 'member'; tenantId: number };

@Component({
  selector: 'app-account-editor',
  imports: [
    FormsModule,
    MatSelectModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
  ],
  templateUrl: './account-editor.html',
})
export class AccountEditor implements DialogDismissal {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<AccountEditor, boolean>);
  readonly action = inject<AccountAction>(MAT_DIALOG_DATA);
  readonly text = injectTranslations(tenantTranslations);
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);

  canDismiss() {
    return !this.busy();
  }

  async save(form: NgForm) {
    if (this.busy() || form.invalid) {
      return;
    }

    const action = this.action;
    const path =
      action.kind === 'business'
        ? accountsPath + '/entries/' + (form.value.namespaceId ?? action.entries[0].namespaceId)
        : '/api/workspaces/' + action.tenantId + '/members';
    this.busy.set(true);
    this.error.set(null);

    try {
      await firstValueFrom(
        this.http.post(path, {
          username: form.value.username,
          password: form.value.password,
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
