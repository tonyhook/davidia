import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCheckboxModule } from '@angular/material/checkbox';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';

import { firstValueFrom } from 'rxjs';

import { activeLanguage, injectTranslations } from '@davidia/plugin-api';

import { directoryFailure, type DirectoryFailure } from '@core/http/directory-failure';
import { directoryTranslations } from '@core/i18n/directory-translations';

import { choices, type EditorData } from './records';

@Component({
  selector: 'app-grant-editor',
  imports: [
    FormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatDialogModule,
    MatFormFieldModule,
    MatInputModule,
  ],
  templateUrl: './grant-editor.html',
})
export class GrantEditor {
  private readonly http = inject(HttpClient);
  private readonly ref = inject(MatDialogRef<GrantEditor, boolean>);
  readonly language = inject(activeLanguage);
  readonly text = injectTranslations(directoryTranslations);
  readonly data = inject<EditorData>(MAT_DIALOG_DATA);
  readonly choices = choices(this.data);
  readonly permissions = new Set(this.data.item?.permissions);
  readonly targets = new Set(this.data.item?.targets);
  readonly busy = signal(false);
  readonly error = signal<DirectoryFailure | null>(null);

  toggle<T>(selection: Set<T>, key: T, checked: boolean) {
    if (checked) {
      selection.add(key);
    } else {
      selection.delete(key);
    }
  }

  async save(form: NgForm) {
    if (form.invalid || this.busy()) {
      return;
    }
    const { path, item } = this.data;
    const body = {
      name: form.value.name,
      version: item?.version,
      permissions: [...this.permissions],
      targets: [...this.targets],
    };
    this.error.set(null);
    this.busy.set(true);
    this.ref.disableClose = true;
    try {
      await firstValueFrom(
        item ? this.http.put(path + '/' + item.id, body) : this.http.post(path, body),
      );
      this.ref.close(true);
    } catch (error) {
      this.error.set(directoryFailure(error, this.data.roles ? 'duplicateRole' : 'changed'));
    } finally {
      this.busy.set(false);
      this.ref.disableClose = false;
    }
  }
}
