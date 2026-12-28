import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import type { DialogDismissal } from '#core/dialogs/dialogs';
import { managementFailure } from '#core/http/management-failure';

import { entriesPath, entryEdit, type ClientEntry } from './entries';
import { clientTranslations } from './translations';

@Component({
  selector: 'app-entry-editor',
  imports: [
    FormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
    MatProgressBarModule,
    MatSlideToggleModule,
  ],
  templateUrl: './entry-editor.html',
})
export class EntryEditor implements DialogDismissal {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<EntryEditor, ClientEntry>);

  readonly text = injectTranslations(clientTranslations);
  readonly item = inject<ClientEntry | 'new'>(MAT_DIALOG_DATA);
  readonly enabled = signal(this.item === 'new' || this.item.enabled);
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof managementFailure> | null>(null);

  canDismiss() {
    return !this.busy();
  }

  async save(form: NgForm) {
    if (form.invalid || this.busy() || this.error() === 'staleVersion') {
      return;
    }

    const body = entryEdit(this.item, form.value.host, this.enabled());
    this.busy.set(true);
    this.error.set(null);

    try {
      const request =
        this.item === 'new'
          ? this.http.post<ClientEntry>(entriesPath, body)
          : this.http.put<ClientEntry>(entriesPath + '/' + this.item.id, body);
      this.ref.close(await firstValueFrom(request));
    } catch (error) {
      this.error.set(managementFailure(error));
    } finally {
      this.busy.set(false);
    }
  }
}
