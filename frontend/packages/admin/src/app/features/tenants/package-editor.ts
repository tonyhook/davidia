import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import { firstValueFrom } from 'rxjs';

import { activeLanguage, injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';
import { managementFailure } from '#core/http/management-failure';

import {
  packageEdit,
  packagesPath,
  permissionLabels,
  type PermissionCatalog,
  type Plan,
} from './access-model';
import type { Tenant } from './records';
import { tenantTranslations } from './translations';

export interface PackageEditorData {
  item: Plan | 'new';
  tenants: Tenant[];
  catalog: PermissionCatalog;
}

@Component({
  selector: 'app-package-editor',
  imports: [
    FormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
  ],
  templateUrl: './package-editor.html',
  styleUrl: './selection-editor.scss',
})
export class PackageEditor implements DialogDismissal {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<PackageEditor, Plan>);
  private readonly language = inject(activeLanguage);
  readonly text = injectTranslations(tenantTranslations);
  readonly data = inject<PackageEditorData>(MAT_DIALOG_DATA);
  readonly item = this.data.item;
  readonly permissions = new Set(this.item === 'new' ? [] : this.item.permissions);
  readonly tenantIds = new Set(this.item === 'new' ? [] : this.item.tenantIds);
  readonly options = computed(() => {
    const { catalog } = this.data;
    const options = permissionLabels(catalog, this.language());
    return [
      {
        label: 'packageMembers' as const,
        items: options.filter(({ key }) => catalog[key].scope === 'TENANT'),
      },
      {
        label: 'packageConsumers' as const,
        items: options.filter(({ key }) => catalog[key].scope === 'CONSUMER'),
      },
    ].filter((group) => group.items.length > 0);
  });
  readonly removed = [...this.permissions].filter((key) => !Object.hasOwn(this.data.catalog, key));
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);

  canDismiss() {
    return !this.busy();
  }

  toggle<T>(items: Set<T>, value: T, checked: boolean) {
    if (checked) {
      items.add(value);
    } else {
      items.delete(value);
    }
  }

  hasRemoved() {
    return this.removed.some((key) => this.permissions.has(key));
  }

  async save(form: NgForm) {
    if (this.busy() || form.invalid || this.hasRemoved()) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    try {
      const body = packageEdit(
        form.value.name,
        [...this.permissions],
        [...this.tenantIds],
        this.item,
      );
      const result = await firstValueFrom(
        this.item === 'new'
          ? this.http.post<Plan>(packagesPath, body)
          : this.http.put<Plan>(packagesPath + '/' + this.item.id, body),
      );
      this.ref.close(result);
    } catch (error) {
      this.error.set(managementFailure(error));
    } finally {
      this.busy.set(false);
    }
  }
}
