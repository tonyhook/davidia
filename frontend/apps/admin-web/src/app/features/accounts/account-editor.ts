import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { directoryFailure, type DirectoryFailure } from '@core/http/directory-failure';
import { directoryTranslations } from '@core/i18n/directory-translations';

import type { AccountAction } from './records';

@Component({
  selector: 'app-account-editor',
  imports: [FormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule],
  templateUrl: './account-editor.html',
})
export class AccountEditor {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<AccountEditor, boolean>);
  readonly text = injectTranslations(directoryTranslations);
  readonly data = inject<AccountAction>(MAT_DIALOG_DATA);
  readonly busy = signal(false);
  readonly error = signal<DirectoryFailure | null>(null);

  async save(form: NgForm) {
    if (form.invalid || this.busy()) {
      return;
    }
    const { path, action } = this.data;
    this.error.set(null);
    this.busy.set(true);
    this.ref.disableClose = true;
    try {
      if (action === 'create' || action === 'appoint') {
        await firstValueFrom(
          this.http.post(
            path,
            this.data.administratorId ? { administratorId: this.data.administratorId } : form.value,
          ),
        );
      } else if (action === 'reset') {
        await firstValueFrom(this.http.put(path + '/password', form.value));
      } else {
        const changes = {
          grant: ['ADMINISTRATOR', true],
          revoke: ['ADMINISTRATOR', false],
          enable: ['ENABLED', true],
          disable: ['ENABLED', false],
          suspend: ['MEMBERSHIP', false],
          resume: ['MEMBERSHIP', true],
        };
        const [attribute, value] = changes[action];
        await firstValueFrom(
          this.http.put(path, {
            attribute,
            value,
          }),
        );
      }
      this.ref.close(true);
    } catch (error) {
      this.error.set(directoryFailure(error, conflictFor(action)));
    } finally {
      this.busy.set(false);
      this.ref.disableClose = false;
    }
  }
}

function conflictFor(
  action: AccountAction['action'],
): 'duplicate' | 'occupied' | 'conflict' | 'changed' {
  switch (action) {
    case 'create':
      return 'duplicate';
    case 'appoint':
      return 'occupied';
    case 'disable':
    case 'suspend':
    case 'revoke':
      return 'conflict';
    default:
      return 'changed';
  }
}
