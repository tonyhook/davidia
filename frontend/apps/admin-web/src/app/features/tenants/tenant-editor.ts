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

import type { Account } from '@features/accounts/records';

import { failure, tenantsPath, type Tenant, type TenantEntry } from './records';
import { tenantTranslations } from './translations';

export interface TenantEditorData {
  item: Tenant | 'new';
  entries: TenantEntry[];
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
export class TenantEditor {
  private readonly ref = inject(MatDialogRef<TenantEditor, Tenant>);
  private readonly http = inject(HttpClient);
  readonly text = injectTranslations(tenantTranslations);
  private readonly data = inject<TenantEditorData>(MAT_DIALOG_DATA);
  readonly item = this.data.item;
  readonly entries = this.data.entries;
  readonly enabled = signal(this.item === 'new' || this.item.enabled);
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof failure> | null>(null);

  readonly administratorId = signal(0);
  readonly candidates = signal<Account[]>([]);
  private selected?: number;

  ngOnInit() {
    if (this.item === 'new' && this.entries.length === 1) {
      void this.selectEntry(this.entries[0].namespaceId);
    }
  }

  async selectEntry(namespaceId: number) {
    this.selected = namespaceId;
    this.administratorId.set(0);
    this.candidates.set([]);
    this.error.set(null);
    if (!namespaceId) {
      return;
    }
    try {
      const accounts = await firstValueFrom(
        this.http.get<Account[]>('/api/entries/' + namespaceId + '/accounts'),
      );
      if (this.selected === namespaceId) {
        this.candidates.set(accounts.filter((a) => a.enabled));
      }
    } catch (error) {
      if (this.selected === namespaceId) {
        this.error.set(failure(error));
      }
    }
  }

  async save(form: NgForm) {
    if (form.invalid) {
      form.control.markAllAsTouched();
      return;
    }
    if (this.busy()) {
      return;
    }
    this.error.set(null);
    this.busy.set(true);
    this.ref.disableClose = true;
    const body = { name: form.value.name };
    try {
      const result = await firstValueFrom(
        this.item === 'new'
          ? this.http.post<Tenant>(tenantsPath, {
              ...body,
              administratorId: this.administratorId() || undefined,
              username: form.value.username,
              password: form.value.password,
              namespaceId:
                this.entries.length === 1 ? this.entries[0].namespaceId : form.value.namespaceId,
            })
          : this.http.put<Tenant>(tenantsPath + '/' + this.item.id, {
              ...body,
              enabled: this.enabled(),
              version: this.item.version,
            }),
      );
      this.ref.close(result);
    } catch (error) {
      this.error.set(failure(error));
    } finally {
      this.busy.set(false);
      this.ref.disableClose = false;
    }
  }
}
