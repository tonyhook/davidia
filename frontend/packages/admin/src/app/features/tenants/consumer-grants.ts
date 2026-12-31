import { HttpClient } from '@angular/common/http';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatProgressBarModule } from '@angular/material/progress-bar';

import { firstValueFrom } from 'rxjs';

import { activeLanguage, injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';
import { managementFailure } from '#core/http/management-failure';

import { ConsumerAssignments } from './consumer-assignments';
import type { ConsumerState, ConsumerUser } from './consumer-model';
import { previewGrants } from './consumer-preview';
import { tenantTranslations } from './translations';

export interface ConsumerGrantsData {
  path: string;
  state: ConsumerState;
  user: ConsumerUser;
}

@Component({
  selector: 'app-consumer-grants',
  imports: [
    ConsumerAssignments,
    FormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatDialogModule,
    MatProgressBarModule,
  ],
  templateUrl: './consumer-grants.html',
  styleUrl: './consumer-grants.scss',
})
export class ConsumerGrantsEditor implements DialogDismissal {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<ConsumerGrantsEditor, boolean>);
  private readonly language = inject(activeLanguage);
  readonly text = injectTranslations(tenantTranslations);
  readonly data = inject<ConsumerGrantsData>(MAT_DIALOG_DATA);
  readonly user = this.data.user;
  readonly groups = Object.values(this.data.state.groups);
  readonly effectiveCount = Object.keys(this.user.effective).length;
  readonly permissions = signal(this.user.permissions);
  readonly selectedRoles = signal(this.user.roles);
  readonly memberships = signal(this.user.groups);
  readonly preview = computed(() =>
    previewGrants(this.data.state, {
      ...this.user,
      permissions: this.permissions(),
      roles: this.selectedRoles(),
      groups: this.memberships(),
    }),
  );
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);

  canDismiss() {
    return !this.busy();
  }

  label(key: string) {
    const permission = this.data.state.permissions[key];
    if (!permission) {
      return key + this.text().outsidePackage;
    }
    return this.language() === 'en' ? permission.en : permission.zh;
  }

  source(path: string[]) {
    if (!path.length) {
      return this.text().directSource;
    }
    const label = path[0] === 'role' ? this.text().roleSource : this.text().groupSource;
    return label + ' · ' + path.slice(1).join(' → ');
  }

  toggleGroup(id: number, checked: boolean) {
    this.memberships.update((groups) =>
      checked ? [...groups, id] : groups.filter((group) => group !== id),
    );
  }

  async save() {
    if (this.busy()) {
      return;
    }

    this.busy.set(true);
    this.error.set(null);

    try {
      const body = {
        kind: 'subject',
        id: this.user.id || null,
        key: this.user.key,
        name: null,
        permissions: this.permissions(),
        roles: this.selectedRoles(),
        groups: this.memberships(),
        revision: this.data.state.revision,
        remove: false,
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
