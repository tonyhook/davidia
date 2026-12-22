import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule, type NgForm } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatTooltipModule } from '@angular/material/tooltip';

import { firstValueFrom } from 'rxjs';

import { injectTranslations } from '@davidia/plugin-api';

import { failure, type TenantApp } from './records';
import { appTranslations } from './translations';

export interface AppEditorData {
  item: TenantApp | 'new';
  path: string;
}

@Component({
  selector: 'app-app-editor',
  imports: [
    FormsModule,
    MatButtonModule,
    MatDialogModule,
    MatFormFieldModule,
    MatIconModule,
    MatInputModule,
    MatProgressBarModule,
    MatSlideToggleModule,
    MatTooltipModule,
  ],
  templateUrl: './app-editor.html',
})
export class AppEditor {
  private readonly ref = inject(MatDialogRef<AppEditor, TenantApp>);
  private readonly http = inject(HttpClient);
  readonly text = injectTranslations(appTranslations);
  private readonly data = inject<AppEditorData>(MAT_DIALOG_DATA);
  readonly item = this.data.item;

  readonly enabled = signal(this.item === 'new' || this.item.enabled);
  readonly busy = signal(false);
  readonly error = signal<ReturnType<typeof failure> | null>(null);

  async save(form: NgForm) {
    if (form.invalid) {
      form.control.markAllAsTouched();
      return;
    }
    if (this.busy()) {
      return;
    }
    this.error.set(null);
    this.busy.set(true);
    this.ref.disableClose = true;
    const body = { name: form.value.name };
    try {
      const result = await firstValueFrom(
        this.item === 'new'
          ? this.http.post<TenantApp>(this.data.path, body)
          : this.http.put<TenantApp>(this.data.path + '/' + this.item.id, {
              ...body,
              enabled: this.enabled(),
              version: this.item.version,
            }),
      );
      this.ref.close(result);
    } catch (error) {
      this.error.set(failure(error));
    } finally {
      this.busy.set(false);
      this.ref.disableClose = false;
    }
  }
}
