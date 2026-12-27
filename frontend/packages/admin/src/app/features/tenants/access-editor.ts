import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';
import { managementFailure } from '#core/http/management-failure';

import {
  accessEdit,
  type AccessEntry,
  type AccessKind,
  type Choice,
  type ItemId,
} from './access-model';
import { tenantTranslations } from './translations';

export interface AccessEditorData {
  item: AccessEntry | 'new';
  remove: boolean;
  kind: AccessKind;
  path: string;
  options: Choice[];
}

@Component({
  selector: 'app-access-editor',
  imports: [
    FormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
  ],
  templateUrl: './access-editor.html',
  styleUrl: './selection-editor.scss',
})
export class AccessEditor implements DialogDismissal {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<AccessEditor, boolean>);
  readonly text = injectTranslations(tenantTranslations);
  readonly data = inject<AccessEditorData>(MAT_DIALOG_DATA);
  readonly item = this.data.item;
  readonly roles = this.data.kind === 'roles';
  readonly selected = new Set(this.item === 'new' ? [] : this.item.items);
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);
  readonly options = this.buildOptions();

  private buildOptions() {
    const options = this.data.options.filter(
      (option) => !option.disabled || this.selected.has(option.id),
    );
    const known = new Set(options.map((option) => option.id));

    for (const id of this.selected) {
      if (!known.has(id)) {
        options.push({
          id,
          name: String(id),
          hint: '',
          disabled: true,
        });
      }
    }

    return options;
  }

  canDismiss() {
    return !this.busy();
  }

  toggle(id: ItemId, checked: boolean) {
    if (checked) {
      this.selected.add(id);
    } else {
      this.selected.delete(id);
    }
  }

  async save(form: NgForm) {
    if (this.busy() || form.invalid) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    try {
      const { item, kind, path } = this.data;
      if (this.data.remove && item !== 'new') {
        await firstValueFrom(
          this.http.delete<void>(path + '/' + item.id, { params: { version: item.version } }),
        );
      } else {
        const body = accessEdit(kind, form.value.name, this.selected, item);
        await firstValueFrom(
          item === 'new'
            ? this.http.post<void>(path, body)
            : this.http.put<void>(path + '/' + item.id, body),
        );
      }

      this.ref.close(true);
    } catch (error) {
      this.error.set(managementFailure(error));
    } finally {
      this.busy.set(false);
    }
  }
}
