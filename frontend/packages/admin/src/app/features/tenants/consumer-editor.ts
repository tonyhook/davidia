import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';
import { managementFailure } from '#core/http/management-failure';

import { ConsumerAssignments } from './consumer-assignments';
import type { ConsumerEntry, ConsumerKind, ConsumerState } from './consumer-model';
import { tenantTranslations } from './translations';

export interface ConsumerEditorData {
  path: string;
  kind: ConsumerKind;
  state: ConsumerState;
  item: ConsumerEntry | 'new';
  remove: boolean;
}

@Component({
  selector: 'app-consumer-editor',
  imports: [
    ConsumerAssignments,
    FormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
  ],
  templateUrl: './consumer-editor.html',
})
export class ConsumerEditor implements DialogDismissal {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<ConsumerEditor, boolean>);
  readonly text = injectTranslations(tenantTranslations);
  readonly data = inject<ConsumerEditorData>(MAT_DIALOG_DATA);
  readonly item = this.data.item === 'new' ? null : this.data.item;
  readonly permissions = signal(this.item?.permissions ?? []);
  readonly selectedRoles = signal(
    this.data.kind === 'group' ? (this.item?.roles ?? []) : undefined,
  );
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);

  canDismiss() {
    return !this.busy();
  }

  async save(form: NgForm) {
    if (this.busy() || form.invalid) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    try {
      const body = {
        kind: this.data.kind,
        id: this.item?.id || null,
        key: null,
        name: this.data.remove ? this.item?.name : form.value.name,
        permissions: this.permissions(),
        roles: this.selectedRoles() ?? [],
        groups: [],
        revision: this.data.state.revision,
        remove: this.data.remove,
      };

      await firstValueFrom(this.http.put<void>(this.data.path, body));
      this.ref.close(true);
    } catch (error) {
      this.error.set(managementFailure(error));
    } finally {
      this.busy.set(false);
    }
  }
}
