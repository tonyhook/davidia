import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';
import { managementFailure } from '#core/http/management-failure';

import { grantSelections, type RoleGrants } from './access-model';
import { tenantTranslations } from './translations';

export interface RoleGrantsData {
  path: string;
  grants: RoleGrants;
}

@Component({
  selector: 'app-role-grants',
  imports: [MatButtonModule, MatCheckboxModule, MatDialogModule, MatProgressBarModule],
  templateUrl: './role-grants.html',
  styleUrl: './selection-editor.scss',
})
export class RoleGrantsEditor implements DialogDismissal {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<RoleGrantsEditor, boolean>);
  readonly text = injectTranslations(tenantTranslations);
  readonly data = inject<RoleGrantsData>(MAT_DIALOG_DATA);
  readonly selection = grantSelections(this.data.grants);
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);

  canDismiss() {
    return !this.busy();
  }

  toggle(ids: Set<number>, id: number, checked: boolean) {
    if (checked) {
      ids.add(id);
    } else {
      ids.delete(id);
    }
  }

  async save() {
    if (this.busy()) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    try {
      const body = {
        version: this.data.grants.role.version,
        directIds: [...this.selection.direct],
        groupIds: [...this.selection.groups],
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
