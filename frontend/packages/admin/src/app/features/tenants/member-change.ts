import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';
import { managementFailure } from '#core/http/management-failure';

import { tenantTranslations } from './translations';

export interface MemberChangeData {
  tenantId: number;
  id: number;
  name: string;
  change: 'APPOINT' | 'REVOKE' | 'SUSPEND' | 'RESTORE';
}

export interface MemberChangeResult {
  currentMember: boolean;
}

@Component({
  selector: 'app-member-change',
  imports: [MatButtonModule, MatDialogModule, MatProgressBarModule],
  templateUrl: './member-change.html',
})
export class MemberChange implements DialogDismissal {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<MemberChange, MemberChangeResult>);
  readonly data = inject<MemberChangeData>(MAT_DIALOG_DATA);
  readonly text = injectTranslations(tenantTranslations);
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);

  canDismiss() {
    return !this.busy();
  }

  async confirm() {
    if (this.busy()) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);
    try {
      const { tenantId, id, change } = this.data;
      const path = '/api/workspaces/' + tenantId + '/members/' + id;
      const result = await firstValueFrom(this.http.post<MemberChangeResult>(path, { change }));

      this.ref.close(result);
    } catch (error) {
      this.error.set(managementFailure(error));
    } finally {
      this.busy.set(false);
    }
  }
}
