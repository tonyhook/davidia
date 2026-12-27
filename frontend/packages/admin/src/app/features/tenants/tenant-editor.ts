import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';
import { managementFailure } from '#core/http/management-failure';

import {
  firstAdministrator,
  tenantEntriesPath,
  tenantsPath,
  type Candidate,
  type Tenant,
  type TenantEntry,
} from './records';
import { tenantTranslations } from './translations';

export interface TenantEditorData {
  item: Tenant | 'new';
  entries: TenantEntry[];
  recovery: boolean;
}

@Component({
  selector: 'app-tenant-editor',
  imports: [
    FormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
    MatSelectModule,
    MatSlideToggleModule,
  ],
  templateUrl: './tenant-editor.html',
})
export class TenantEditor implements DialogDismissal {
  private readonly ref = inject(MatDialogRef<TenantEditor, Tenant>);
  private readonly http = inject(HttpClient);
  readonly text = injectTranslations(tenantTranslations);
  private readonly data = inject<TenantEditorData>(MAT_DIALOG_DATA);
  readonly item = this.data.item;
  readonly recovery = this.data.recovery;
  readonly entries = this.data.entries;
  readonly enabled = signal(this.item === 'new' || this.item.enabled);
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);

  readonly administratorId = signal(0);
  readonly candidates = signal<Candidate[]>([]);
  readonly loading = signal(false);
  private request = 0;

  canDismiss() {
    return !this.busy();
  }

  ngOnInit() {
    if (this.item !== 'new' && this.recovery) {
      void this.selectEntry(this.item.namespaceId);
    } else if (this.item === 'new' && this.entries.length === 1) {
      void this.selectEntry(this.entries[0].namespaceId);
    }
  }

  async selectEntry(namespaceId: number) {
    const current = ++this.request;
    this.administratorId.set(0);
    this.candidates.set([]);
    this.error.set(null);
    this.loading.set(!!namespaceId);

    if (!namespaceId) {
      return;
    }

    try {
      const accounts = await firstValueFrom(
        this.http.get<Candidate[]>(tenantEntriesPath + '/' + namespaceId + '/candidates'),
      );
      if (current === this.request) {
        this.candidates.set(accounts);
      }
    } catch (error) {
      if (current === this.request) {
        this.error.set(managementFailure(error));
      }
    } finally {
      if (current === this.request) {
        this.loading.set(false);
      }
    }
  }

  async save(form: NgForm) {
    if (form.invalid) {
      form.control.markAllAsTouched();
      return;
    }
    if (this.busy() || this.loading()) {
      return;
    }

    this.error.set(null);
    this.busy.set(true);

    const body = { name: form.value.name };
    try {
      const result = await firstValueFrom(
        this.item === 'new'
          ? this.http.post<Tenant>(tenantsPath, {
              ...body,
              ...firstAdministrator(this.administratorId(), form.value),
              namespaceId:
                this.entries.length === 1 ? this.entries[0].namespaceId : form.value.namespaceId,
            })
          : this.recovery
            ? this.http.post<Tenant>(
                tenantsPath + '/' + this.item.id + '/administrator',
                firstAdministrator(this.administratorId(), form.value),
              )
            : this.http.put<Tenant>(tenantsPath + '/' + this.item.id, {
                ...body,
                enabled: this.enabled(),
                version: this.item.version,
              }),
      );

      this.ref.close(result);
    } catch (error) {
      this.error.set(managementFailure(error));
    } finally {
      this.busy.set(false);
    }
  }
}
