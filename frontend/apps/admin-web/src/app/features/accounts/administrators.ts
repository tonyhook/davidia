import { HttpClient } from '@angular/common/http';
import { Component, inject, signal, type OnInit } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule } from '@angular/material/dialog';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { directoryFailure, type DirectoryFailure } from '@core/http/directory-failure';
import { directoryTranslations } from '@core/i18n/directory-translations';

import { AccountEditor } from './account-editor';
import type {
  Account,
  AccountAction,
  Administrator,
  AdministratorDialogData,
  AdministratorList,
} from './records';

@Component({
  selector: 'app-administrators',
  imports: [MatButtonModule, MatDialogModule],
  templateUrl: './administrators.html',
})
export class Administrators implements OnInit {
  private readonly dialog = inject(MatDialog);
  private readonly http = inject(HttpClient);
  readonly data = inject<AdministratorDialogData>(MAT_DIALOG_DATA);
  readonly text = injectTranslations(directoryTranslations);
  readonly result = signal<AdministratorList | null>(null);
  readonly error = signal<DirectoryFailure | null>(null);
  readonly candidates = signal<Account[]>([]);

  async ngOnInit() {
    try {
      const result = await firstValueFrom(this.http.get<AdministratorList>(this.data.path));
      this.result.set(result);
      if (result.vacant && this.data.tenant && this.data.namespaceId) {
        this.candidates.set(
          (
            await firstValueFrom(
              this.http.get<Account[]>('/api/entries/' + this.data.namespaceId + '/accounts'),
            )
          ).filter((a) => a.enabled),
        );
      }
    } catch (error) {
      this.error.set(directoryFailure(error));
    }
  }

  async edit(target?: Administrator, appoint = false) {
    const path = this.data.path;
    const ref = this.dialog.open<AccountEditor, AccountAction, boolean>(AccountEditor, {
      data:
        !target || appoint
          ? {
              action: 'appoint',
              path,
              username: target?.username,
              administratorId: target?.id,
            }
          : {
              action: 'reset',
              path: path + '/' + target.id,
              username: target.username,
            },
    });
    if (await firstValueFrom(ref.afterClosed())) {
      location.reload();
    }
  }
}
