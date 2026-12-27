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

import { entryEdit, tenantEntriesPath, type TenantEntry } from './records';
import { tenantTranslations } from './translations';

@Component({
  selector: 'app-namespace-editor',
  imports: [
    FormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
    MatSelectModule,
  ],
  templateUrl: './namespace-editor.html',
})
export class NamespaceEditor implements DialogDismissal {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<NamespaceEditor, TenantEntry>);
  readonly entries = inject<TenantEntry[]>(MAT_DIALOG_DATA);
  readonly text = injectTranslations(tenantTranslations);
  readonly item = signal<TenantEntry | 'new'>('new');
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);

  canDismiss() {
    return !this.busy();
  }

  select(item: TenantEntry | 'new', form: NgForm) {
    this.item.set(item);
    this.error.set(null);
    form.resetForm({ host: item === 'new' ? '' : item.host });
  }

  async save(form: NgForm) {
    const item = this.item();
    if (form.invalid || this.busy() || this.error() === 'staleVersion') {
      return;
    }

    const body = entryEdit(item, form.value.host);
    this.busy.set(true);
    this.error.set(null);
    try {
      const request =
        item === 'new'
          ? this.http.post<TenantEntry>(tenantEntriesPath, body)
          : this.http.put<TenantEntry>(tenantEntriesPath + '/' + item.namespaceId, body);
      this.ref.close(await firstValueFrom(request));
    } catch (error) {
      this.error.set(managementFailure(error));
    } finally {
      this.busy.set(false);
    }
  }
}
